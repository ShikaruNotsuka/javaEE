package uy.cargauy.ejb;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import uy.cargauy.common.AccessControl;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.InspectionVehicleService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.InspectionVehicleDto;
import uy.cargauy.entity.InspectionCaseStatus;
import uy.cargauy.entity.Vehicle;

@Stateless
public class InspectionVehicleBean implements InspectionVehicleService {

    private static final ZoneId ZONE = ZoneId.of("America/Montevideo");
    private static final String PERMIT_STATUS_ORDER =
            "CASE WHEN v.permitStartAt > :todayStart THEN 0 "
                    + "WHEN v.permitExpirationAt < :todayStart THEN 2 ELSE 1 END";
    private static final String ITV_STATUS_ORDER =
            "CASE WHEN v.itvExpirationAt >= :todayStart THEN 0 ELSE 1 END";

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    public InspectionVehicleBean() {
    }

    InspectionVehicleBean(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public List<InspectionVehicleDto> listVehicles(AuthenticatedUser caller, Long companyId, String sort) {
        AccessControl.requireRole(caller, Roles.OFFICIAL);
        Sort sortOrder = Sort.parse(sort);
        LocalDate today = LocalDate.now(ZONE);
        OffsetDateTime todayStart = today.atStartOfDay(ZONE).toOffsetDateTime();

        String queryText = """
                SELECT v, c.legalName,
                    (SELECT COUNT(ic) FROM InspectionCase ic
                     WHERE ic.vehicle = v AND ic.status IN :openStatuses)
                FROM Vehicle v JOIN v.company c
                WHERE (:companyId IS NULL OR v.companyId = :companyId)
                ORDER BY %s, v.licensePlate ASC, v.id ASC
                """.formatted(sortOrder.expression());
        TypedQuery<Object[]> query = entityManager.createQuery(queryText, Object[].class)
                .setParameter("companyId", companyId)
                .setParameter("openStatuses", List.of(
                        InspectionCaseStatus.DETECTED,
                        InspectionCaseStatus.NOTIFIED,
                        InspectionCaseStatus.IN_RESPONSE_PERIOD));
        // Solo los órdenes por estado del permiso y por ITV comparan contra hoy. Hibernate rechaza
        // un parámetro que la consulta no tiene, así que se carga únicamente cuando se usa.
        if (queryText.contains(":todayStart")) {
            query.setParameter("todayStart", todayStart);
        }

        return query.getResultList().stream()
                .map(row -> toDto(row, today))
                .toList();
    }

    private InspectionVehicleDto toDto(Object[] row, LocalDate today) {
        Vehicle vehicle = (Vehicle) row[0];
        LocalDate permitStart = vehicle.getPermitStartAt().atZoneSameInstant(ZONE).toLocalDate();
        LocalDate permitEnd = vehicle.getPermitExpirationAt().atZoneSameInstant(ZONE).toLocalDate();
        LocalDate itvEnd = vehicle.getItvExpirationAt().atZoneSameInstant(ZONE).toLocalDate();

        InspectionVehicleDto dto = new InspectionVehicleDto();
        dto.setId(vehicle.getId());
        dto.setCompanyId(vehicle.getCompanyId());
        dto.setCompanyName((String) row[1]);
        dto.setLicensePlate(vehicle.getLicensePlate());
        dto.setVehicleStatus(permitStart.isAfter(today)
                ? "PERMIT_NOT_STARTED"
                : permitEnd.isBefore(today) ? "PERMIT_EXPIRED" : "PERMIT_VALID");
        dto.setPermitStartOn(permitStart.toString());
        dto.setPermitExpiresOn(permitEnd.toString());
        dto.setItvExpiresOn(itvEnd.toString());
        dto.setItvValid(!itvEnd.isBefore(today));
        dto.setOpenCaseCount((Long) row[2]);
        return dto;
    }

    private record Sort(String expression) {
        private static Sort parse(String rawSort) {
            if (rawSort == null || rawSort.isBlank()) {
                return new Sort("c.legalName ASC");
            }
            String[] parts = rawSort.trim().toLowerCase(Locale.ROOT).split(":", -1);
            if (parts.length > 2 || parts[0].isBlank()) {
                throw invalidSort();
            }
            String direction = parts.length == 1 || parts[1].isBlank() ? "ASC" : switch (parts[1]) {
                case "asc" -> "ASC";
                case "desc" -> "DESC";
                default -> throw invalidSort();
            };
            String field = switch (parts[0]) {
                case "company" -> "c.legalName";
                case "plate" -> "v.licensePlate";
                case "permitstart" -> "v.permitStartAt";
                case "permitend" -> "v.permitExpirationAt";
                case "status" -> PERMIT_STATUS_ORDER;
                case "itv" -> ITV_STATUS_ORDER;
                case "opencases" -> "(SELECT COUNT(ic) FROM InspectionCase ic "
                        + "WHERE ic.vehicle = v AND ic.status IN :openStatuses)";
                default -> throw invalidSort();
            };
            return new Sort(field + " " + direction);
        }

        private static ServiceException invalidSort() {
            return ServiceException.validation(
                    "Orden inválido. Usá company, plate, permitStart, permitEnd, status, itv u openCases.");
        }
    }
}
