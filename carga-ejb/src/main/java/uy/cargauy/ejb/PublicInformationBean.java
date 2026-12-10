package uy.cargauy.ejb;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.PublicPermitDto;
import uy.cargauy.common.dto.PublicStatisticsDto;
import uy.cargauy.common.dto.PublicStatisticsDto.Aggregate;
import uy.cargauy.common.dto.PublicStatisticsDto.MonthlyAggregate;

/** Public, scalar projections: never serialize entities or identifying aggregates. */
@Stateless
public class PublicInformationBean {
    public static final int MINIMUM_COMPANY_COUNT = 5;
    private static final ZoneId ZONE = ZoneId.of("America/Montevideo");

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    private Clock clock = Clock.system(ZONE);

    public PublicPermitDto permits(String registrationNumber) {
        String number = registrationNumber == null ? "" : registrationNumber.trim();
        if (!number.matches("[0-9]{12}")) {
            throw new ServiceException(ServiceException.Type.VALIDATION, "INVALID_REGISTRATION_NUMBER",
                    "Ingresá un RUT de 12 dígitos, sin puntos ni guiones.");
        }
        LocalDate today = LocalDate.now(clock);
        List<?> rows = entityManager.createNativeQuery("""
                select c.active, count(v.id),
                       count(v.id) filter (where v.permit_expiration_at < :today),
                       count(v.id) filter (where v.permit_start_at >= :tomorrow)
                from company c
                left join vehicle v on v.company_id = c.id
                where c.registration_number = :registrationNumber
                group by c.id, c.active
                """)
                .setParameter("registrationNumber", number)
                .setParameter("today", today.atStartOfDay(ZONE).toOffsetDateTime())
                .setParameter("tomorrow", today.plusDays(1).atStartOfDay(ZONE).toOffsetDateTime())
                .getResultList();
        if (rows.isEmpty()) {
            throw new ServiceException(ServiceException.Type.NOT_FOUND, "COMPANY_NOT_FOUND",
                    "No se encontró una empresa registrada con ese RUT.");
        }
        Object[] row = (Object[]) rows.getFirst();
        String status = count(row[1]) == 0 ? "NO_PERMITS"
                : count(row[2]) > 0 ? "EXPIRED"
                : count(row[3]) > 0 ? "NOT_YET_VALID" : "VALID";
        return new PublicPermitDto(Boolean.TRUE.equals(row[0]), status);
    }

    public PublicStatisticsDto statistics(String requestedYear) {
        LocalDate today = LocalDate.now(clock);
        int year = parseYear(requestedYear, today.getYear());
        var dayStart = today.atStartOfDay(ZONE).toOffsetDateTime();
        var nextDay = today.plusDays(1).atStartOfDay(ZONE).toOffsetDateTime();
        Number companies = (Number) entityManager.createNativeQuery(
                "select count(*) from company where active = true").getSingleResult();
        Object[] vehicles = (Object[]) entityManager.createNativeQuery("""
                select count(v.id), count(distinct v.company_id)
                from vehicle v join company c on c.id = v.company_id
                where c.active = true
                  and v.permit_start_at < :tomorrow
                  and v.permit_expiration_at >= :today
                  and v.itv_expiration_at >= :today
                """)
                .setParameter("today", dayStart).setParameter("tomorrow", nextDay).getSingleResult();

        // Fixed, closed calendar months prevent querying overlapping custom ranges.
        // TRIP_END is the source of truth used by TripBean/DriverBean as well.
        LocalDate end = year == today.getYear() ? today.withDayOfMonth(1) : LocalDate.of(year + 1, 1, 1);
        List<?> rows = entityManager.createNativeQuery("""
                with completed as (
                    select trip_id, min(event_at) as completed_at
                    from trip_event where event_type = 'TRIP_END'
                    group by trip_id
                )
                select extract(month from completed_at at time zone 'America/Montevideo'),
                       count(t.id), count(distinct v.company_id),
                       count(distinct t.vehicle_id), count(distinct t.driver_user_id)
                from completed e
                join trip t on t.id = e.trip_id
                join vehicle v on v.id = t.vehicle_id
                where completed_at >= :start and completed_at < :end
                group by 1 order by 1
                """)
                .setParameter("start", LocalDate.of(year, 1, 1).atStartOfDay(ZONE).toOffsetDateTime())
                .setParameter("end", end.atStartOfDay(ZONE).toOffsetDateTime())
                .getResultList();
        Map<Integer, Object[]> byMonth = new HashMap<>();
        for (Object value : rows) {
            Object[] row = (Object[]) value;
            byMonth.put(((Number) row[0]).intValue(), row);
        }
        List<MonthlyAggregate> months = new ArrayList<>();
        for (int month = 1; month <= (year == today.getYear() ? today.getMonthValue() - 1 : 12); month++) {
            Object[] row = byMonth.get(month);
            boolean suppressed = row == null || count(row[2]) < MINIMUM_COMPANY_COUNT
                    || count(row[3]) < MINIMUM_COMPANY_COUNT || count(row[4]) < MINIMUM_COMPANY_COUNT;
            months.add(new MonthlyAggregate(YearMonth.of(year, month).toString(),
                    suppressed ? null : count(row[1]), suppressed));
        }
        return new PublicStatisticsDto(MINIMUM_COMPANY_COUNT, today.toString(), year,
                aggregate(companies.longValue(), companies.longValue()),
                aggregate(count(vehicles[0]), count(vehicles[1])), months);
    }

    private static Aggregate aggregate(long count, long companies) {
        boolean suppressed = companies < MINIMUM_COMPANY_COUNT;
        return new Aggregate(suppressed ? null : count, suppressed);
    }

    private static long count(Object value) { return ((Number) value).longValue(); }

    private static int parseYear(String value, int currentYear) {
        if (value == null) return currentYear;
        if (value.matches("[0-9]{4}")) {
            int year = Integer.parseInt(value);
            if (year >= 2000 && year <= currentYear) return year;
        }
        throw new ServiceException(ServiceException.Type.VALIDATION, "INVALID_YEAR",
                "Ingresá un año entre 2000 y " + currentYear + ".");
    }
}
