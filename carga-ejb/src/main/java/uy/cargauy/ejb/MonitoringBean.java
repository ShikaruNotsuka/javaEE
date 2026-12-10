package uy.cargauy.ejb;

import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import uy.cargauy.common.AccessControl;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.MonitoringService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.MonitoringTripDto;
import uy.cargauy.common.dto.MonitoringTripDto.*;

@Stateless
@TransactionAttribute(TransactionAttributeType.SUPPORTS)
public class MonitoringBean implements MonitoringService {
    private static final ZoneId ZONE = ZoneId.of("America/Montevideo");
    private static final String SOURCE = """
            with trip_state as (
                select trip_id,
                       min(event_at) filter (where event_type = 'TRIP_START') as started_at,
                       min(event_at) filter (where event_type = 'TRIP_END') as finished_at
                from trip_event where event_type in ('TRIP_START', 'TRIP_END') group by trip_id
            ), monitored as (
                select t.id, t.vehicle_id, t.guide_id, s.started_at, s.finished_at,
                       case when s.finished_at is not null then 'FINISHED'
                            when s.started_at is not null then 'IN_PROGRESS' else 'ASSIGNED' end as status
                from trip t left join trip_state s on s.trip_id = t.id
            )
            """;
    private static final String JOINS = """
            from monitored m join vehicle v on v.id = m.vehicle_id
            join company c on c.id = v.company_id join guide g on g.id = m.guide_id
            """;
    private static final String COLUMNS = """
            select m.id, m.status, c.id, c.trade_name, c.registration_number, c.active,
                   v.id, v.license_plate, g.id, g.origin, g.destination, g.client_industry,
                   g.cargo_volume, g.guide_at, m.started_at, m.finished_at
            """;

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    @Override
    public Page list(AuthenticatedUser user, String status, String companyId, String from,
            String to, String page, String size) {
        AccessControl.requireRole(user, Roles.OFFICIAL);
        int pageNumber = integer(page, 0, 0, Integer.MAX_VALUE, "page");
        int pageSize = integer(size, 20, 1, 100, "size");
        long offset = (long) pageNumber * pageSize;
        if (offset > Integer.MAX_VALUE) throw ServiceException.validation("La página solicitada es demasiado grande.");
        Map<String, Object> parameters = new LinkedHashMap<>();
        StringBuilder where = new StringBuilder(" where 1=1");
        if (present(status)) {
            if (!Set.of("ASSIGNED", "IN_PROGRESS", "FINISHED").contains(status)) {
                throw ServiceException.validation("El estado debe ser ASSIGNED, IN_PROGRESS o FINISHED.");
            }
            where.append(" and m.status = :status");
            parameters.put("status", status);
        }
        if (present(companyId)) {
            where.append(" and c.id = :companyId");
            parameters.put("companyId", positiveId(companyId, "companyId"));
        }
        LocalDate first = date(from, "from");
        LocalDate last = date(to, "to");
        if (first != null && last != null && first.isAfter(last)) {
            throw ServiceException.validation("La fecha desde no puede ser posterior a la fecha hasta.");
        }
        if (first != null) {
            where.append(" and g.guide_at >= :from");
            parameters.put("from", first.atStartOfDay(ZONE).toOffsetDateTime());
        }
        if (last != null) {
            where.append(" and g.guide_at < :to");
            parameters.put("to", last.plusDays(1).atStartOfDay(ZONE).toOffsetDateTime());
        }
        long total = ((Number) bind(entityManager.createNativeQuery(SOURCE + "select count(*) " + JOINS + where),
                parameters).getSingleResult()).longValue();
        List<?> rows = bind(entityManager.createNativeQuery(SOURCE + COLUMNS + JOINS + where + """
                 order by case m.status when 'IN_PROGRESS' then 0 when 'ASSIGNED' then 1 else 2 end,
                          g.guide_at desc, m.id desc
                """), parameters).setFirstResult((int) offset).setMaxResults(pageSize).getResultList();
        return new Page(rows.stream().map(row -> trip((Object[]) row)).toList(), pageNumber, pageSize, total);
    }

    @Override
    public Detail detail(AuthenticatedUser user, Long tripId) {
        AccessControl.requireRole(user, Roles.OFFICIAL);
        if (tripId == null || tripId <= 0) throw ServiceException.validation("El identificador del viaje debe ser positivo.");
        List<?> trips = entityManager.createNativeQuery(SOURCE + COLUMNS + JOINS + " where m.id = :id")
                .setParameter("id", tripId).getResultList();
        if (trips.isEmpty()) throw ServiceException.notFound("No se encontró el viaje solicitado.");
        // A fixed number of scalar queries for a detail, independent of collection sizes.
        List<Event> events = rows("""
                select id, cast(event_type as text), event_at, event_volume, incident_description, photo_url
                from trip_event where trip_id = :id order by event_at, id
                """, tripId).stream().map(r -> new Event(r[0].toString(), text(r[1]), time(r[2]),
                        decimal(r[3]), text(r[4]), text(r[5]))).toList();
        List<Weighing> weighings = rows("""
                select w.id, w.peripheral_node_id, n.name, w.toll_name, w.recorded_weight, w.recorded_at
                from weighing w join peripheral_node n on n.id = w.peripheral_node_id
                where w.trip_id = :id order by w.recorded_at, w.id
                """, tripId).stream().map(r -> new Weighing(id(r[0]), id(r[1]), text(r[2]), text(r[3]),
                        decimal(r[4]), time(r[5]))).toList();
        List<?> positions = entityManager.createNativeQuery("""
                select p.id, p.peripheral_node_id, n.name, p.latitude, p.longitude, p.recorded_at
                from tracking_position p join peripheral_node n on n.id = p.peripheral_node_id
                where p.trip_id = :id order by p.recorded_at desc, p.id desc
                """).setParameter("id", tripId).setMaxResults(1).getResultList();
        Position position = null;
        if (!positions.isEmpty()) {
            Object[] r = (Object[]) positions.getFirst();
            position = new Position(id(r[0]), id(r[1]), text(r[2]), ((Number) r[3]).doubleValue(),
                    ((Number) r[4]).doubleValue(), time(r[5]));
        }
        List<InspectionCase> cases = rows("""
                select id, case_type, cast(status as text), evidence, originated_at, deadline_at
                from inspection_case where trip_id = :id order by originated_at desc, id desc
                """, tripId).stream().map(r -> new InspectionCase(id(r[0]), text(r[1]), text(r[2]),
                        text(r[3]), time(r[4]), time(r[5]))).toList();
        return new Detail(trip((Object[]) trips.getFirst()), events, weighings, position, cases);
    }

    private List<Object[]> rows(String sql, Long tripId) {
        return entityManager.createNativeQuery(sql).setParameter("id", tripId).getResultList()
                .stream().map(row -> (Object[]) row).toList();
    }

    private static Query bind(Query query, Map<String, Object> values) {
        values.forEach(query::setParameter);
        return query;
    }

    private static MonitoringTripDto trip(Object[] r) {
        return new MonitoringTripDto(id(r[0]), text(r[1]), new Company(id(r[2]), text(r[3]), text(r[4]), Boolean.TRUE.equals(r[5])),
                new Vehicle(id(r[6]), text(r[7])), new Guide(id(r[8]), text(r[9]), text(r[10]), text(r[11]),
                decimal(r[12]), time(r[13])), time(r[14]), time(r[15]));
    }

    private static boolean present(String value) { return value != null && !value.isEmpty(); }
    private static Long id(Object value) { return value == null ? null : ((Number) value).longValue(); }
    private static String text(Object value) { return value == null ? null : value.toString(); }
    private static BigDecimal decimal(Object value) { return value == null ? null : new BigDecimal(value.toString()); }
    private static String time(Object value) {
        if (value == null) return null;
        if (value instanceof OffsetDateTime dateTime) return dateTime.toString();
        if (value instanceof Timestamp timestamp) return timestamp.toInstant().atOffset(ZoneOffset.UTC).toString();
        if (value instanceof Instant instant) return instant.atOffset(ZoneOffset.UTC).toString();
        throw new IllegalArgumentException("Unsupported database timestamp type: " + value.getClass().getName());
    }

    private static long positiveId(String value, String field) {
        try {
            if (value.matches("[0-9]+")) {
                long number = Long.parseLong(value);
                if (number > 0) return number;
            }
        } catch (NumberFormatException ignored) { }
        throw ServiceException.validation("El campo " + field + " debe ser un identificador positivo.");
    }

    private static int integer(String value, int defaultValue, int min, int max, String field) {
        if (!present(value)) return defaultValue;
        try {
            if (value.matches("[0-9]+")) {
                int number = Integer.parseInt(value);
                if (number >= min && number <= max) return number;
            }
        } catch (NumberFormatException ignored) { }
        throw ServiceException.validation("El campo " + field + " debe estar entre " + min + " y " + max + ".");
    }

    private static LocalDate date(String value, String field) {
        if (!present(value)) return null;
        try {
            if (value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                LocalDate date = LocalDate.parse(value);
                if (date.getYear() >= 1 && date.getYear() < 9999) return date;
            }
        } catch (DateTimeParseException ignored) { }
        throw ServiceException.validation("El campo " + field + " debe ser una fecha válida YYYY-MM-DD.");
    }
}
