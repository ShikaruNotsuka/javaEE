package uy.cargauy.ejb;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;

import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import uy.cargauy.common.dto.TripCreateDto;
import uy.cargauy.common.dto.EventItemDto;
import uy.cargauy.common.AccessControl;
import uy.cargauy.common.AccessDeniedException;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.TripService;
import uy.cargauy.common.dto.TripDto;
import uy.cargauy.ejb.client.GeoRoutingClientBean;
import uy.cargauy.ejb.client.GeoRoutingClientBean.GeoPoint;
import uy.cargauy.entity.AppUser;
import uy.cargauy.entity.Company;
import uy.cargauy.entity.Guide;
import uy.cargauy.entity.Trip;
import uy.cargauy.entity.TripEventType;
import uy.cargauy.entity.Vehicle;
import uy.cargauy.entity.TripEvent;

@Stateless
public class TripBean implements TripService {

    private static final Logger LOGGER = Logger.getLogger(TripBean.class.getName());
    private static final ZoneId ZONE = ZoneId.of("America/Montevideo");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999.99"); // numeric(12,2)

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    @EJB
    private GeoRoutingClientBean geoRoutingClient;

    public TripBean() {
    }

    TripBean(EntityManager entityManager, GeoRoutingClientBean geoRoutingClient) {
        this.entityManager = entityManager;
        this.geoRoutingClient = geoRoutingClient;
    }

    @Override
    public List<TripDto> list(AuthenticatedUser user) {
        Long companyId = authorize(user);
        List<Trip> trips = entityManager.createQuery("""
                select t from Trip t
                join fetch t.guide
                join fetch t.vehicle
                where t.vehicle.companyId = :companyId
                order by t.id desc
                """, Trip.class)
                .setParameter("companyId", companyId)
                .getResultList();
        List<Long> tripIds = trips.stream().map(Trip::getId).toList();
        List<Long> driverIds = trips.stream().map(Trip::getDriverUserId).distinct().toList();

        Map<Long, String> statuses = statusesOf(tripIds);
        Map<Long, String> names = driverNamesOf(driverIds);

        return trips.stream()
                .map(t -> toDto(t, statuses.get(t.getId()), names.get(t.getDriverUserId())))
                .toList();
    }

    @Override
    public TripDto create(AuthenticatedUser user, TripCreateDto data) {
        Long companyId = authorize(user);
        if (data == null) {
            throw ServiceException.validation("Faltan los datos del viaje.");
        }
        // CU-20 2.C: una empresa dada de baja no registra viajes nuevos.
        Company company = entityManager.find(Company.class, companyId);
        if (company != null && !company.isActive()) {
            throw new ServiceException(ServiceException.Type.CONFLICT, "COMPANY_INACTIVE",
                    "La empresa está dada de baja y no puede registrar viajes.");
        }

        // Validacion de la guía
        String origin = text(data.getOrigin(), "El origen", 300);
        String destination = text(data.getDestination(), "El destino", 300);
        String clientIndustry = text(data.getClientIndustry(), "El rubro del cliente", 160);
        BigDecimal cargoVolume = positive(data.getCargoVolume(), "El volumen de carga");
        OffsetDateTime guideAt = dateTime(data.getGuideAt(), "la guia");

        LocalDate tripDay = guideAt.atZoneSameInstant(ZONE).toLocalDate();
        if (tripDay.isBefore(LocalDate.now(ZONE))) {
            throw ServiceException.validation("La fecha de la guia no puede ser anterior a hoy.");
        }

        // Validacion del vehiculo
        if (data.getVehicleId() == null) {
            throw ServiceException.validation("El vehiculo es obligatorio.");
        }
        Vehicle vehicle = entityManager.find(Vehicle.class, data.getVehicleId());
        if (vehicle == null || !companyId.equals(vehicle.getCompanyId())) {
            throw ServiceException.validation("El vehiculo indicado no existe.");
        }

        LocalDate itvExpirationAt = toLocalDate(vehicle.getItvExpirationAt());
        LocalDate permitStartAt = toLocalDate(vehicle.getPermitStartAt());
        LocalDate permitExpirationAt = toLocalDate(vehicle.getPermitExpirationAt());
        if (itvExpirationAt.isBefore(tripDay)) {
            throw ServiceException.validation("La ITV del vehiculo " + vehicle.getLicensePlate()
                    + " vence el " + itvExpirationAt + ", antes de la fecha del viaje.");
        }
        if (permitStartAt.isAfter(tripDay)) {
            throw ServiceException.validation("El permiso del vehiculo " + vehicle.getLicensePlate()
                    + " recien es valido desde el " + permitStartAt + ".");
        }
        if (permitExpirationAt.isBefore(tripDay)) {
            throw ServiceException.validation("El permiso del vehiculo " + vehicle.getLicensePlate()
                    + " vence el " + permitExpirationAt + ", antes de la fecha del viaje.");
        }

        if (cargoVolume.compareTo(vehicle.getLoadCapacity()) > 0) {
            throw ServiceException.validation("El volumen de carga (" + cargoVolume
                    + ") supera la capacidad del vehiculo " + vehicle.getLicensePlate()
                    + " (" + vehicle.getLoadCapacity() + ").");
        }
        // Validacion del Chofer
        if (data.getDriverId() == null) {
            throw ServiceException.validation("El chofer es obligatorio.");
        }
        AppUser driver = entityManager.find(AppUser.class, data.getDriverId());
        if (driver == null || !driver.isActive() || !companyId.equals(findCompanyOf(driver.getId()))) {
            throw ServiceException.validation("El chofer indicado no existe o esta inactivo.");
        }
        if (!isDriver(driver.getId())) {
            throw ServiceException.validation("El usuario " + driver.getEmail() + " no es chofer.");
        }
        // Disponibilidad del vehiculo
        List<Long> vehicleTripIds = entityManager.createQuery(
                        "select t.id from Trip t where t.vehicle.id = :vehicleId", Long.class)
                .setParameter("vehicleId", vehicle.getId())
                .getResultList();
        if (anyActive(vehicleTripIds)) {
            throw ServiceException.conflict("VEHICLE_BUSY", "El vehiculo " + vehicle.getLicensePlate() + " ya tiene un viaje sin terminar.");
        }
        // y del chofer
        List<Long> driverTripIds = entityManager.createQuery(
                        "select t.id from Trip t where t.driverUserId = :userId", Long.class)
                .setParameter("userId", driver.getId())
                .getResultList();
        if (anyActive(driverTripIds)) {
            throw ServiceException.conflict("DRIVER_BUSY", "El chofer " + driver.getEmail() + " ya tiene un viaje sin terminar.");
        }
        // Guardar los datos en la bd
        Guide guide = new Guide();
        guide.setClientIndustry(clientIndustry);
        guide.setDestination(destination);
        guide.setGuideAt(guideAt);
        guide.setOrigin(origin);
        guide.setCargoVolume(cargoVolume);

        // CU-18c: Geocodificación de origen y destino con direcUnica de IDE Uruguay (modo degradado si falla)
        geocodeGuideEndpoints(guide, origin, destination);

        entityManager.persist(guide);

        Trip trip = new Trip();
        trip.setGuide(guide);
        trip.setVehicle(vehicle);
        trip.setManagedByUserId(user.getId());
        trip.setDriverUserId(driver.getId());
        entityManager.persist(trip);
        entityManager.flush();
        return toDto(trip, TripStatus.ASSIGNED, driver.getEmail());
    }

    @Override
    public List<TripDto.DriverRef> listDrivers(AuthenticatedUser user) {
        Long companyId = authorize(user);
        List<?> rows = entityManager.createNativeQuery("""
                select u.id, u.email, u.national_id, u.active
                from app_user u
                join company_membership m on m.user_id = u.id
                join app_user_role ur on ur.user_id = u.id
                join app_role r on r.id = ur.role_id
                where m.company_id = ?1 AND cast(r.role as text) = ?2 AND u.active = true
                order by u.email
                """)
                .setParameter(1, companyId)
                .setParameter(2, Roles.DRIVER)
                .getResultList();
        return rows.stream()
                .map(row -> {
                    Object[] cols = (Object[]) row;
                    Long id = ((Number) cols[0]).longValue();
                    String email = (String) cols[1];
                    String nationalId = cols.length > 2 && cols[2] != null ? cols[2].toString() : null;
                    Boolean active = cols.length > 3 && cols[3] instanceof Boolean b ? b : Boolean.TRUE;
                    return new TripDto.DriverRef(id, email, email, nationalId, active);
                })
                .toList();
    }

    private Long authorize(AuthenticatedUser user) {
        AccessControl.requireRole(user, Roles.RESPONSIBLE);
        return AccessControl.requireCompany(user);
    }

    private Map<Long, String> statusesOf(List<Long> tripIds) {
        if (tripIds.isEmpty()) {
            return Map.of();
        }

        List<Object[]> rows = entityManager.createQuery("""
                        select e.trip.id, e.eventType
                        from TripEvent e
                        where e.trip.id in :tripIds
                        order by e.eventAt
                        """, Object[].class)
                .setParameter("tripIds", tripIds)
                .getResultList();
        Map<Long, List<String>> eventsByTrip = new HashMap<>();
        for (Object[] row : rows) {
            Long idTrip = (Long) row[0];
            String eventType = ((TripEventType) row[1]).name();
            if (!eventsByTrip.containsKey(idTrip))
                eventsByTrip.put(idTrip, new ArrayList<>());
            eventsByTrip.get(idTrip).add(eventType);
        }
        Map<Long, String> statuses = new HashMap<>();
        for (Long tripId : tripIds) {
            List<String> events = eventsByTrip.getOrDefault(tripId, List.of());
            statuses.put(tripId, TripStatus.from(events));
        }
        return statuses;
    }

    private Map<Long, String> driverNamesOf(List<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        List<Object[]> rows = entityManager.createQuery("""
                select u.id, u.email
                from AppUser u
                where u.id in :userIds
                """, Object[].class)
                .setParameter("userIds", userIds)
                .getResultList();
        Map<Long, String> drivers = new HashMap<>();
        for (Object[] row : rows) {
            Long idUser = (Long) row[0];
            String email = (String) row[1];
            drivers.put(idUser, email);
        }
        return drivers;
    }

    private TripDto toDto(Trip trip, String status, String driverName) {
        Guide guide = trip.getGuide();
        String guideAt = guide.getGuideAt().atZoneSameInstant(ZONE).toLocalDateTime().toString();
        Vehicle vehicle = trip.getVehicle();

        TripDto dto = new TripDto();
        dto.setId(trip.getId());
        dto.setStatus(status);
        dto.setGuide(new TripDto.GuideRef(guide.getId(), guide.getOrigin(), guide.getDestination(), guide.getClientIndustry(), guide.getCargoVolume(), guideAt));
        dto.setVehicle(new TripDto.VehicleRef(vehicle.getId(), vehicle.getLicensePlate()));
        dto.setDriver(new TripDto.DriverRef(trip.getDriverUserId(), driverName));
        return dto;
    }

    private String text(String value, String label, int maxLength) {
        if (isBlank(value)) {
            throw ServiceException.validation(label + " es obligatoria/o.");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw ServiceException.validation(label + " admite como maximo " + maxLength + " caracteres.");
        }
        return trimmed;
    }

    private BigDecimal positive(BigDecimal value, String label) {
        if (value == null || value.signum() <= 0) {
            throw ServiceException.validation(label + " debe ser un numero mayor que cero.");
        }
        BigDecimal rounded = value.setScale(2, RoundingMode.HALF_UP);
        if (rounded.compareTo(MAX_AMOUNT) > 0) {
            throw ServiceException.validation(label + " es demasiado grande.");
        }
        return rounded;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private OffsetDateTime dateTime(String value, String label) {
        if (isBlank(value)) {
            throw ServiceException.validation("La fecha de " + label + " es obligatoria.");
        }
        try {
            LocalDateTime datetime = LocalDateTime.parse(value.trim());
            return datetime.atZone(ZONE).toOffsetDateTime();
        } catch (DateTimeParseException e) {
            throw ServiceException.validation("La fecha de " + label + " no es valida (formato AAAA-MM-DDTHH:MM).");
        }
    }

    private static LocalDate toLocalDate(OffsetDateTime dateTime) {
        return dateTime == null ? null : dateTime.atZoneSameInstant(ZONE).toLocalDate();
    }

    private boolean isDriver(Long userId) {
        return hasRole(userId, Roles.DRIVER);
    }
    private boolean hasRole(Long userId, String role) {
        Number count = (Number) entityManager.createNativeQuery("""
                        select count(*)
                        from app_user_role ur
                        join app_role r on r.id = ur.role_id
                        where ur.user_id = ?1 and cast(r.role as text) = ?2
                        """)
                .setParameter(1, userId)
                .setParameter(2, role)
                .getSingleResult();
        return count.longValue() > 0;
    }

    private Long findCompanyOf(Long userId) {
        List<?> rows = entityManager.createNativeQuery(
                        "select m.company_id from company_membership m where m.user_id = ?1")
                .setParameter(1, userId)
                .getResultList();

        return rows.isEmpty() ? null : ((Number) rows.get(0)).longValue();
    }

    private boolean anyActive(List<Long> tripIds) {
        return statusesOf(tripIds).values().stream()
                .anyMatch(TripStatus::isActive);
    }

    @Override
    public List<EventItemDto> getTripEventsForCompanyResponsible(Long responsibleUserId, Long tripId) {
        if (tripId == null || tripId <= 0) {
            throw ServiceException.validation("El identificador del viaje no es valido.");
        }
        if (responsibleUserId == null || responsibleUserId <= 0) {
            throw new AccessDeniedException("Se requiere un usuario responsable valido.");
        }
        Trip trip = entityManager.find(Trip.class, tripId);
        if (trip == null) {
            throw ServiceException.notFound("El viaje no existe.");
        }

        // 2. Validar seguridad: que el viaje pertenezca a la empresa del usuario responsable.
        //    AccessDeniedException (403) es @ApplicationException: el EJB no la envuelve.
        boolean isResponsible = checkIfUserIsResponsibleForTripCompany(responsibleUserId, trip);
        if (!isResponsible) {
            throw new AccessDeniedException("El viaje pertenece a otra empresa.");
        }

        TypedQuery<TripEvent> query = entityManager.createQuery(
                "SELECT e FROM TripEvent e WHERE e.trip.id = :tripId ORDER BY e.eventAt ASC",
                TripEvent.class
        );
        query.setParameter("tripId", tripId);
        List<TripEvent> tripEvents = query.getResultList();

        return tripEvents.stream().map(event -> new EventItemDto(
                event.getId() != null ? event.getId().toString() : null,
                tripId,
                event.getType(),
                event.getEventAt(),
                event.getEventVolume() != null ? event.getEventVolume().toString() : null,
                event.getDescription()
        )).toList();
    }

    private boolean checkIfUserIsResponsibleForTripCompany(Long userId, Trip trip) {
        if (trip.getVehicle() == null || trip.getVehicle().getCompanyId() == null) {
            return false;
        }
        // company_membership no guarda el rol: el rol sale de app_user_role.
        return trip.getVehicle().getCompanyId().equals(findCompanyOf(userId))
                && hasRole(userId, Roles.RESPONSIBLE);
    }

    private void geocodeGuideEndpoints(Guide guide, String origin, String destination) {
        if (geoRoutingClient == null) {
            return;
        }
        try {
            GeoPoint originPoint = geoRoutingClient.geocodeAddress(origin);
            if (originPoint != null) {
                guide.setOriginLat(originPoint.latitude());
                guide.setOriginLon(originPoint.longitude());
            } else {
                LOGGER.log(Level.WARNING, "Modo degradado IDE: no se pudo geocodificar el origen \"{0}\".", origin);
            }
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Modo degradado IDE: error al geocodificar origen \"" + origin + "\": " + e.getMessage());
        }

        try {
            GeoPoint destinationPoint = geoRoutingClient.geocodeAddress(destination);
            if (destinationPoint != null) {
                guide.setDestinationLat(destinationPoint.latitude());
                guide.setDestinationLon(destinationPoint.longitude());
            } else {
                LOGGER.log(Level.WARNING, "Modo degradado IDE: no se pudo geocodificar el destino \"{0}\".", destination);
            }
        } catch (Exception e) {
            LOGGER.log(Level.WARNING, "Modo degradado IDE: error al geocodificar destino \"" + destination + "\": " + e.getMessage());
        }
    }
}
