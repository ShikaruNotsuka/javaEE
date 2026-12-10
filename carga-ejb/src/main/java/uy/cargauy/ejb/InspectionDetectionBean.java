package uy.cargauy.ejb;

import jakarta.ejb.Asynchronous;
import jakarta.ejb.EJB;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import uy.cargauy.common.AccessControl;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.InspectionCaseService;
import uy.cargauy.common.InspectionDetectionService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.InspectionCaseCreateDto;
import uy.cargauy.common.dto.InspectionCaseDto;
import uy.cargauy.ejb.client.GeoRoutingClientBean;
import uy.cargauy.ejb.client.GeoRoutingClientBean.GeoPoint;
import uy.cargauy.ejb.client.GeoRoutingClientBean.RouteResult;
import uy.cargauy.entity.Guide;
import uy.cargauy.entity.InspectionParameter;
import uy.cargauy.entity.TrackingPosition;
import uy.cargauy.entity.Trip;
import uy.cargauy.entity.TripEvent;
import uy.cargauy.entity.TripEventType;
import uy.cargauy.entity.TripRoute;
import uy.cargauy.entity.Vehicle;
import uy.cargauy.entity.Weighing;

@Stateless
public class InspectionDetectionBean implements InspectionDetectionService {
	
    private static final Logger LOGGER = Logger.getLogger(InspectionDetectionBean.class.getName());
    private static final ZoneId ZONE = ZoneId.of("America/Montevideo");
	public static final String CASE_TYPE_ROUTE_DEVIATION = "ROUTE_DEVIATION";
	
    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    @EJB
    private InspectionCaseService inspectionCaseService;

    @EJB
    private GeoRoutingClientBean geoRoutingClient;

    public InspectionDetectionBean() {
    }

    InspectionDetectionBean(EntityManager entityManager, InspectionCaseService inspectionCaseService) {
        this(entityManager, inspectionCaseService, null);
    }

    InspectionDetectionBean(
            EntityManager entityManager,
            InspectionCaseService inspectionCaseService,
            GeoRoutingClientBean geoRoutingClient) {
        this.entityManager = entityManager;
        this.inspectionCaseService = inspectionCaseService;
        this.geoRoutingClient = geoRoutingClient;
    }

    @Override
    public List<InspectionCaseDto> evaluateWeighing(AuthenticatedUser caller, Long weighingId) {
        AccessControl.requireRole(caller, Roles.OFFICIAL, Roles.AUTHORITY, Roles.ADMINISTRATOR);
        if (weighingId == null || weighingId <= 0) {
            throw ServiceException.validation("El identificador del pesaje no es valido.");
        }
        Weighing weighing = entityManager.find(Weighing.class, weighingId);
        if (weighing == null) {
            throw ServiceException.notFound("El pesaje indicado no existe.");
        }
        return evaluateWeighingEntity(weighing);
    }

    @Asynchronous
    @Override
    public void evaluateWeighingAsync(Long weighingId) {
        if (weighingId == null || weighingId <= 0) {
            return;
        }
        Weighing weighing = entityManager.find(Weighing.class, weighingId);
        if (weighing != null) {
            evaluateWeighingEntity(weighing);
        }
    }

    @Override
    public List<InspectionCaseDto> evaluateTrackingPosition(AuthenticatedUser caller, Long trackingPositionId) {
        AccessControl.requireRole(caller, Roles.OFFICIAL, Roles.AUTHORITY, Roles.ADMINISTRATOR);
        if (trackingPositionId == null || trackingPositionId <= 0) {
            throw ServiceException.validation("El identificador de la posicion de tracking no es valido.");
        }
        TrackingPosition position = entityManager.find(TrackingPosition.class, trackingPositionId);
        if (position == null) {
            throw ServiceException.notFound("La posicion de tracking indicada no existe.");
        }
        return evaluateTrackingEntity(position);
    }

    @Asynchronous
    @Override
    public void evaluateTrackingPositionAsync(Long trackingPositionId) {
        if (trackingPositionId == null || trackingPositionId <= 0) {
            return;
        }
        TrackingPosition position = entityManager.find(TrackingPosition.class, trackingPositionId);
        if (position != null) {
            evaluateTrackingEntity(position);
        }
    }

    @Override
    public List<InspectionCaseDto> evaluateTripEvent(AuthenticatedUser caller, UUID tripEventId) {
        AccessControl.requireRole(caller, Roles.OFFICIAL, Roles.AUTHORITY, Roles.ADMINISTRATOR);
        if (tripEventId == null) {
            throw ServiceException.validation("El identificador del evento de viaje es obligatorio.");
        }
        TripEvent tripEvent = entityManager.find(TripEvent.class, tripEventId);
        if (tripEvent == null) {
            throw ServiceException.notFound("El evento de viaje indicado no existe.");
        }
        return evaluateTripEventEntity(tripEvent);
    }

    @Asynchronous
    @Override
    public void evaluateTripEventAsync(UUID tripEventId) {
        if (tripEventId == null) {
            return;
        }
        TripEvent tripEvent = entityManager.find(TripEvent.class, tripEventId);
        if (tripEvent != null) {
            evaluateTripEventEntity(tripEvent);
        }
    }

    @Override
    public List<InspectionCaseDto> evaluateAllPending(AuthenticatedUser caller) {
        AccessControl.requireRole(caller, Roles.OFFICIAL, Roles.AUTHORITY, Roles.ADMINISTRATOR);
        Map<Long, InspectionCaseDto> detectedById = new LinkedHashMap<>();

	List<Weighing> weighings = entityManager.createQuery(
                "SELECT w FROM Weighing w WHERE NOT EXISTS ("
                        + "SELECT 1 FROM InspectionCase ic WHERE ic.weighing = w"
                        + ") ORDER BY w.recordedAt ASC, w.id ASC",
                Weighing.class)
        .getResultList();
        for (Weighing w : weighings) {
            for (InspectionCaseDto c : evaluateWeighingEntity(w)) {
                detectedById.put(c.getId(), c);
            }
        }

	List<TrackingPosition> positions = entityManager.createQuery(
                "SELECT p FROM TrackingPosition p WHERE NOT EXISTS ("
                        + "SELECT 1 FROM InspectionCase ic WHERE ic.trackingPosition = p"
                        + ") ORDER BY p.recordedAt ASC, p.id ASC",
                TrackingPosition.class)
        .getResultList();
        for (TrackingPosition p : positions) {
            for (InspectionCaseDto c : evaluateTrackingEntity(p)) {
                detectedById.put(c.getId(), c);
            }
        }

	List<TripEvent> events = entityManager.createQuery(
                "SELECT e FROM TripEvent e WHERE NOT EXISTS ("
                        + "SELECT 1 FROM InspectionCase ic WHERE ic.tripEvent = e"
                        + ") ORDER BY e.eventAt ASC",
                TripEvent.class)
        .getResultList();
        for (TripEvent e : events) {
            for (InspectionCaseDto c : evaluateTripEventEntity(e)) {
                detectedById.put(c.getId(), c);
            }
        }

        return new ArrayList<>(detectedById.values());
    }

    // ------------------------------------------------------------------
    // Evaluación de un pesaje (CU-08, CU-09 y CU-10)
    // ------------------------------------------------------------------

    private List<InspectionCaseDto> evaluateWeighingEntity(Weighing weighing) {
        List<InspectionCaseDto> detected = new ArrayList<>();
        Vehicle vehicle = resolveVehicleForWeighing(weighing);
        if (vehicle == null) {
            return detected;
        }

        Trip directTrip = resolveDirectTripForWeighing(weighing);
        Trip resolvedTrip = resolveActiveTripForActivity(vehicle, directTrip, weighing.getRecordedAt());

        // CU-08: Detectar exceso de carga
        InspectionCaseDto overweightCase = checkOverweight(weighing, vehicle, resolvedTrip);
        if (overweightCase != null) {
            detected.add(overweightCase);
        }

        // CU-09: Detectar vehículo sin habilitación o ITV vigente
        OffsetDateTime referenceTime = resolveReferenceTime(resolvedTrip, weighing.getRecordedAt());
        InspectionCaseDto expiredPermitCase = checkExpiredPermitOrItv(
                vehicle,
                resolvedTrip,
                referenceTime,
                weighing.getId(),
                null,
                null,
                "pesaje en balanza" + (weighing.getTollName() != null ? " (" + weighing.getTollName() + ")" : "")
        );
        if (expiredPermitCase != null) {
            detected.add(expiredPermitCase);
        }

        // CU-10: Detectar viaje sin guía (deduplicado por vehículo y día)
        if (!hasValidActiveTripWithGuide(resolvedTrip)) {
            LocalDate activityDay = toLocalDate(referenceTime);
            InspectionCaseCreateDto createDto = new InspectionCaseCreateDto();
            createDto.setVehicleId(vehicle.getId());
            createDto.setTripId(directTrip != null ? directTrip.getId() : weighing.getTripId());
            createDto.setWeighingId(weighing.getId());
            createDto.setCaseType(CASE_TYPE_UNDECLARED_TRIP);
            createDto.setDedupKey(CASE_TYPE_UNDECLARED_TRIP + ":VEHICLE:" + vehicle.getId() + ":" + activityDay);
            String location = weighing.getTollName() != null ? weighing.getTollName() : "balanza en ruta";
            String evidence = "Actividad en balanza (" + location + ") del vehiculo "
                    + vehicle.getLicensePlate() + " con peso registrado de " + weighing.getRecordedWeight()
                    + " sin un viaje en curso con guia valida.";
            createDto.setEvidence(evidence);
            createDto.setActionGrounds("Deteccion automatica CU-10 (viaje sin guia): " + evidence);
            detected.add(inspectionCaseService.createOrGetCase(null, createDto));
        }

        return detected;
    }

    private Vehicle resolveVehicleForWeighing(Weighing weighing) {
        if (weighing.getVehicle() != null) {
            return weighing.getVehicle();
        }
        if (weighing.getVehicleId() != null) {
            Vehicle byId = entityManager.find(Vehicle.class, weighing.getVehicleId());
            if (byId != null) {
                return byId;
            }
        }
        if (weighing.getLicensePlate() != null && !weighing.getLicensePlate().isBlank()) {
            List<Vehicle> matches = entityManager.createQuery(
                            "SELECT v FROM Vehicle v WHERE v.licensePlate = :plate",
                            Vehicle.class)
                    .setParameter("plate", weighing.getLicensePlate().trim())
                    .getResultList();
            if (!matches.isEmpty()) {
                return matches.get(0);
            }
        }
        return null;
    }

    private Trip resolveDirectTripForWeighing(Weighing weighing) {
        if (weighing.getTrip() != null) {
            return weighing.getTrip();
        }
        if (weighing.getTripId() != null) {
            return entityManager.find(Trip.class, weighing.getTripId());
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Evaluación de una posición de tracking (CU-09, CU-10 y CU-18c)
    // ------------------------------------------------------------------

    private List<InspectionCaseDto> evaluateTrackingEntity(TrackingPosition position) {
        List<InspectionCaseDto> detected = new ArrayList<>();
        Vehicle vehicle = position.getVehicle();
        if (vehicle == null) {
            return detected;
        }

        Trip resolvedTrip = resolveActiveTripForActivity(vehicle, position.getTrip(), position.getRecordedAt());
        if (position.getTrip() == null && resolvedTrip != null) {
            position.setTrip(resolvedTrip);
        }

        // CU-09: Detectar vehículo sin habilitación o ITV vigente
        OffsetDateTime referenceTime = resolveReferenceTime(resolvedTrip, position.getRecordedAt());
        InspectionCaseDto expiredPermitCase = checkExpiredPermitOrItv(
                vehicle,
                resolvedTrip,
                referenceTime,
                null,
                position.getId(),
                null,
                "posicion de tracking (" + position.getLatitude() + ", " + position.getLongitude() + ")"
        );
        if (expiredPermitCase != null) {
            detected.add(expiredPermitCase);
        }

        // CU-10: Detectar viaje sin guía (deduplicado por vehículo y día)
        if (!hasValidActiveTripWithGuide(resolvedTrip)) {
            LocalDate activityDay = toLocalDate(referenceTime);
            InspectionCaseCreateDto createDto = new InspectionCaseCreateDto();
            createDto.setVehicleId(vehicle.getId());
            createDto.setTripId(position.getTrip() != null ? position.getTrip().getId() : null);
            createDto.setTrackingPositionId(position.getId());
            createDto.setCaseType(CASE_TYPE_UNDECLARED_TRIP);
            createDto.setDedupKey(CASE_TYPE_UNDECLARED_TRIP + ":VEHICLE:" + vehicle.getId() + ":" + activityDay);
            String evidence = "Posicion de tracking (" + position.getLatitude() + ", " + position.getLongitude()
                    + ") del vehiculo " + vehicle.getLicensePlate()
                    + " sin un viaje en curso con guia valida.";
            createDto.setEvidence(evidence);
            createDto.setActionGrounds("Deteccion automatica CU-10 (viaje sin guia): " + evidence);
            detected.add(inspectionCaseService.createOrGetCase(null, createDto));
        } else {
            // CU-18c: Detectar desvío de ruta con IDE y OSRM
            InspectionCaseDto deviationCase = checkRouteDeviation(position, vehicle, resolvedTrip);
            if (deviationCase != null) {
                detected.add(deviationCase);
            }
        }

        return detected;
    }

    // ------------------------------------------------------------------
    // Evaluación de un evento de viaje (CU-09)
    // ------------------------------------------------------------------

    private List<InspectionCaseDto> evaluateTripEventEntity(TripEvent tripEvent) {
        List<InspectionCaseDto> detected = new ArrayList<>();
        Trip trip = tripEvent.getTrip();
        if (trip == null || trip.getVehicle() == null) {
            return detected;
        }
        Vehicle vehicle = trip.getVehicle();
        OffsetDateTime referenceTime = resolveReferenceTime(trip, tripEvent.getEventAt());

        InspectionCaseDto expiredPermitCase = checkExpiredPermitOrItv(
                vehicle,
                trip,
                referenceTime,
                null,
                null,
                tripEvent.getId(),
                "evento de viaje " + tripEvent.getEventType()
        );
        if (expiredPermitCase != null) {
            detected.add(expiredPermitCase);
        }
        return detected;
    }

    // ------------------------------------------------------------------
    // Regla CU-08: Exceso de carga
    // ------------------------------------------------------------------

    private InspectionCaseDto checkOverweight(Weighing weighing, Vehicle vehicle, Trip resolvedTrip) {
        BigDecimal recordedWeight = weighing.getRecordedWeight();
        BigDecimal vehicleWeight = vehicle.getWeight();
        BigDecimal loadCapacity = vehicle.getLoadCapacity();
        if (recordedWeight == null || vehicleWeight == null || loadCapacity == null) {
            return null;
        }

        BigDecimal tolerance = resolveOverweightTolerance(weighing.getRecordedAt());
        BigDecimal baseAllowed = vehicleWeight.add(loadCapacity);
        BigDecimal maxAllowed = baseAllowed.add(tolerance);

        if (recordedWeight.compareTo(maxAllowed) <= 0) {
            return null;
        }

        BigDecimal excess = recordedWeight.subtract(maxAllowed);
        Long tripId = resolvedTrip != null ? resolvedTrip.getId()
                : (weighing.getTrip() != null ? weighing.getTrip().getId() : weighing.getTripId());

        String location = weighing.getTollName() != null ? weighing.getTollName() : "balanza en ruta";
        String evidence = "Exceso de carga detectado en " + location + " para el vehiculo "
                + vehicle.getLicensePlate() + ": peso registrado = " + recordedWeight
                + ", maximo permitido = " + maxAllowed + " (peso propio " + vehicleWeight
                + " + capacidad " + loadCapacity
                + (tolerance.signum() > 0 ? " + tolerancia " + tolerance : "")
                + "), exceso = " + excess + ".";

        InspectionCaseCreateDto createDto = new InspectionCaseCreateDto();
        createDto.setVehicleId(vehicle.getId());
        createDto.setTripId(tripId);
        createDto.setWeighingId(weighing.getId());
        createDto.setCaseType(CASE_TYPE_OVERWEIGHT);
        createDto.setDedupKey(CASE_TYPE_OVERWEIGHT + ":WEIGHING:" + weighing.getId());
        createDto.setEvidence(evidence);
        createDto.setActionGrounds("Deteccion automatica CU-08 (exceso de carga): " + evidence);

        return inspectionCaseService.createOrGetCase(null, createDto);
    }

    private BigDecimal resolveOverweightTolerance(OffsetDateTime atTime) {
        return resolveParameterValue(PARAM_OVERWEIGHT_TOLERANCE_KG, atTime);
    }

    private BigDecimal resolveRouteDeviationToleranceKm(OffsetDateTime atTime) {
        return resolveParameterValue(PARAM_ROUTE_DEVIATION_TOLERANCE_KM, atTime);
    }

    private BigDecimal resolveParameterValue(String parameterKey, OffsetDateTime atTime) {
        List<InspectionParameter> params = entityManager.createQuery(
                        "SELECT p FROM InspectionParameter p WHERE p.key = :key ORDER BY p.validFrom DESC",
                        InspectionParameter.class)
                .setParameter("key", parameterKey)
                .getResultList();

        // Prioriza el umbral vigente actualmente (validUntil IS NULL) para que un cambio de
        // parámetro en CU-18 aplique de inmediato sin redesplegar.
        for (InspectionParameter p : params) {
            if (p.getValidUntil() == null && p.getValue() != null && p.getValue().signum() >= 0) {
                return p.getValue();
            }
        }

        OffsetDateTime target = atTime != null ? atTime : OffsetDateTime.now();
        for (InspectionParameter p : params) {
            boolean afterStart = p.getValidFrom() == null || !target.isBefore(p.getValidFrom());
            boolean beforeEnd = p.getValidUntil() == null || !target.isAfter(p.getValidUntil());
            if (afterStart && beforeEnd && p.getValue() != null && p.getValue().signum() >= 0) {
                return p.getValue();
            }
        }
        return BigDecimal.ZERO;
    }

    // ------------------------------------------------------------------
    // Regla CU-18c: Desvío de ruta (ROUTE_DEVIATION) con IDE y OSRM
    // ------------------------------------------------------------------

    private InspectionCaseDto checkRouteDeviation(TrackingPosition position, Vehicle vehicle, Trip trip) {
        if (trip == null || trip.getGuide() == null) {
            return null;
        }
        double lat = position.getLatitude();
        double lon = position.getLongitude();

        List<GeoPoint> polyline = resolveOrFetchTripPolyline(trip);
        if (polyline == null || polyline.size() < 2) {
            LOGGER.log(Level.WARNING,
                    "Modo degradado CU-18c: se saltea evaluacion de desvio de ruta para el viaje ID {0} por falta de polilinea.",
                    trip.getId());
            return null;
        }

        double minDistanceKm = GeoRoutingClientBean.minDistanceToPolylineKm(lat, lon, polyline);
        if (!Double.isFinite(minDistanceKm)) {
            return null;
        }

        BigDecimal distanceBd = BigDecimal.valueOf(minDistanceKm).setScale(3, RoundingMode.HALF_UP);
        BigDecimal toleranceKm = resolveRouteDeviationToleranceKm(position.getRecordedAt());

        if (distanceBd.compareTo(toleranceKm) <= 0) {
            return null;
        }

        Guide guide = trip.getGuide();
        String distanceStr = String.format(Locale.ROOT, "%.2f", distanceBd);
        String toleranceStr = toleranceKm.stripTrailingZeros().toPlainString();
        String evidence = "Desvio de ruta detectado para el vehiculo " + vehicle.getLicensePlate()
                + " en el viaje #" + trip.getId() + " (" + guide.getOrigin() + " -> " + guide.getDestination()
                + "): posicion GPS (" + lat + ", " + lon + ") a " + distanceStr
                + " km de la ruta calculada, superando el umbral vigente de " + toleranceStr + " km.";

        String dedupKey = trip.getId() != null
                ? CASE_TYPE_ROUTE_DEVIATION + ":TRIP:" + trip.getId()
                : CASE_TYPE_ROUTE_DEVIATION + ":VEHICLE:" + vehicle.getId() + ":TRACKING:" + position.getId();

        InspectionCaseCreateDto createDto = new InspectionCaseCreateDto();
        createDto.setVehicleId(vehicle.getId());
        createDto.setTripId(trip.getId());
        createDto.setTrackingPositionId(position.getId());
        createDto.setCaseType(CASE_TYPE_ROUTE_DEVIATION);
        createDto.setDedupKey(dedupKey);
        createDto.setEvidence(evidence);
        createDto.setActionGrounds("Deteccion automatica CU-18c (desvio de ruta): " + evidence);

        return inspectionCaseService.createOrGetCase(null, createDto);
    }

    private List<GeoPoint> resolveOrFetchTripPolyline(Trip trip) {
        GeoRoutingClientBean client = geoRoutingClient != null ? geoRoutingClient : new GeoRoutingClientBean();
        if (trip.getId() != null) {
            List<TripRoute> existingRoutes = entityManager.createQuery(
                            "SELECT r FROM TripRoute r WHERE r.trip.id = :tripId",
                            TripRoute.class)
                    .setParameter("tripId", trip.getId())
                    .getResultList();
            if (!existingRoutes.isEmpty()) {
                TripRoute cached = existingRoutes.get(0);
                List<GeoPoint> points = client.parseStoredPolyline(cached.getPolyline());
                if (points.size() >= 2) {
                    return points;
                }
            }
        }

        Guide guide = trip.getGuide();
        if (guide == null) {
            return List.of();
        }

        // Si la guía no fue geocodificada aún y tenemos cliente configurado, intentamos geocodificar
        if ((guide.getOriginLat() == null || guide.getOriginLon() == null)
                && geoRoutingClient != null && guide.getOrigin() != null && !guide.getOrigin().isBlank()) {
            GeoPoint originPt = geoRoutingClient.geocodeAddress(guide.getOrigin());
            if (originPt != null) {
                guide.setOriginLat(originPt.latitude());
                guide.setOriginLon(originPt.longitude());
            }
        }
        if ((guide.getDestinationLat() == null || guide.getDestinationLon() == null)
                && geoRoutingClient != null && guide.getDestination() != null && !guide.getDestination().isBlank()) {
            GeoPoint destPt = geoRoutingClient.geocodeAddress(guide.getDestination());
            if (destPt != null) {
                guide.setDestinationLat(destPt.latitude());
                guide.setDestinationLon(destPt.longitude());
            }
        }

        if (guide.getOriginLat() == null || guide.getOriginLon() == null
                || guide.getDestinationLat() == null || guide.getDestinationLon() == null) {
            LOGGER.log(Level.WARNING,
                    "Modo degradado IDE: la guia del viaje ID {0} no tiene coordenadas de origen/destino geocodificadas.",
                    trip.getId());
            return List.of();
        }

        if (geoRoutingClient == null) {
            LOGGER.log(Level.WARNING,
                    "Modo degradado OSRM: cliente de ruteo no disponible para el viaje ID {0}.",
                    trip.getId());
            return List.of();
        }

        RouteResult routeResult = geoRoutingClient.fetchRoute(
                guide.getOriginLat(),
                guide.getOriginLon(),
                guide.getDestinationLat(),
                guide.getDestinationLon());

        if (routeResult == null || routeResult.points().size() < 2) {
            LOGGER.log(Level.WARNING,
                    "Modo degradado OSRM: no se pudo obtener la polilinea para el viaje ID {0}.",
                    trip.getId());
            return List.of();
        }

        if (trip.getId() != null) {
            TripRoute tripRoute = new TripRoute();
            tripRoute.setTrip(trip);
            tripRoute.setPolyline(routeResult.polylineJson());
            tripRoute.setDistanceKm(routeResult.distanceKm());
            tripRoute.setCreatedAt(OffsetDateTime.now());
            entityManager.persist(tripRoute);
        }

        return routeResult.points();
    }

    // ------------------------------------------------------------------
    // Regla CU-09: Vehículo sin habilitación o ITV vigente
    // ------------------------------------------------------------------

    private InspectionCaseDto checkExpiredPermitOrItv(
            Vehicle vehicle,
            Trip trip,
            OffsetDateTime referenceTime,
            Long weighingId,
            Long trackingPositionId,
            UUID tripEventId,
            String activityDescription) {

        LocalDate activityDay = toLocalDate(referenceTime != null ? referenceTime : OffsetDateTime.now());
        LocalDate itvExpiration = toLocalDate(vehicle.getItvExpirationAt());
        LocalDate permitStart = toLocalDate(vehicle.getPermitStartAt());
        LocalDate permitExpiration = toLocalDate(vehicle.getPermitExpirationAt());

        List<String> reasons = new ArrayList<>();
        if (itvExpiration != null && itvExpiration.isBefore(activityDay)) {
            reasons.add("ITV vencida el " + itvExpiration);
        }
        if (permitExpiration != null && permitExpiration.isBefore(activityDay)) {
            reasons.add("permiso nacional de circulacion (" + vehicle.getPermitNumber() + ") vencido el " + permitExpiration);
        } else if (permitStart != null && permitStart.isAfter(activityDay)) {
            reasons.add("permiso nacional de circulacion (" + vehicle.getPermitNumber() + ") vigente recien desde " + permitStart);
        }

        if (reasons.isEmpty()) {
            return null;
        }

        String evidence = "Vehiculo " + vehicle.getLicensePlate()
                + " detectado en actividad (" + activityDescription + " en fecha " + activityDay
                + ") sin habilitacion vigente: " + String.join("; ", reasons) + ".";

        String dedupKey = (trip != null && trip.getId() != null)
                ? CASE_TYPE_EXPIRED_PERMIT + ":VEHICLE:" + vehicle.getId() + ":TRIP:" + trip.getId()
                : CASE_TYPE_EXPIRED_PERMIT + ":VEHICLE:" + vehicle.getId() + ":" + activityDay;

        InspectionCaseCreateDto createDto = new InspectionCaseCreateDto();
        createDto.setVehicleId(vehicle.getId());
        createDto.setTripId(trip != null ? trip.getId() : null);
        createDto.setWeighingId(weighingId);
        createDto.setTrackingPositionId(trackingPositionId);
        createDto.setTripEventId(tripEventId);
        createDto.setCaseType(CASE_TYPE_EXPIRED_PERMIT);
        createDto.setDedupKey(dedupKey);
        createDto.setEvidence(evidence);
        createDto.setActionGrounds("Deteccion automatica CU-09 (vehiculo sin habilitacion vigente): " + evidence);

        return inspectionCaseService.createOrGetCase(null, createDto);
    }

    // ------------------------------------------------------------------
    // Regla CU-10: Viaje sin guía y búsqueda de viaje activo del vehículo
    // ------------------------------------------------------------------

    private Trip resolveActiveTripForActivity(Vehicle vehicle, Trip directTrip, OffsetDateTime activityAt) {
        if (directTrip != null) {
            if (isTripActiveAt(directTrip, activityAt)) {
                return directTrip;
            }
            return null;
        }
        if (vehicle == null || vehicle.getId() == null) {
            return null;
        }

        List<Trip> vehicleTrips = entityManager.createQuery(
                        "SELECT t FROM Trip t WHERE t.vehicle.id = :vehicleId ORDER BY t.id DESC",
                        Trip.class)
                .setParameter("vehicleId", vehicle.getId())
                .getResultList();

        for (Trip candidate : vehicleTrips) {
            if (isTripActiveAt(candidate, activityAt)) {
                return candidate;
            }
        }
        return null;
    }

    private boolean isTripActiveAt(Trip trip, OffsetDateTime activityAt) {
        if (trip == null || trip.getGuide() == null) {
            return false;
        }
        if (trip.getId() == null) {
            return TripStatus.isActive(trip.getStatus());
        }
        List<TripEvent> events = entityManager.createQuery(
                        "SELECT e FROM TripEvent e WHERE e.trip.id = :tripId ORDER BY e.eventAt ASC",
                        TripEvent.class)
                .setParameter("tripId", trip.getId())
                .getResultList();

        List<String> eventTypes = new ArrayList<>();
        for (TripEvent e : events) {
            // Si tenemos fecha de la actividad (pesaje/tracking) y el evento de fin ocurrió antes de esa actividad,
            // entonces al momento de la actividad el viaje ya estaba FINISHED.
            if (activityAt != null && e.getEventAt() != null && e.getEventAt().isAfter(activityAt)) {
                continue;
            }
            TripEventType typeEnum = e.getEventTypeEnum();
            if (typeEnum != null) {
                eventTypes.add(typeEnum.name());
            }
        }
        String statusAtActivity = TripStatus.from(eventTypes);
        return TripStatus.isActive(statusAtActivity);
    }

    private static boolean hasValidActiveTripWithGuide(Trip trip) {
        if (trip == null) {
            return false;
        }
        Guide guide = trip.getGuide();
        return guide != null
                && guide.getOrigin() != null && !guide.getOrigin().isBlank()
                && guide.getDestination() != null && !guide.getDestination().isBlank()
                && guide.getCargoVolume() != null && guide.getCargoVolume().signum() > 0;
    }

    private static OffsetDateTime resolveReferenceTime(Trip trip, OffsetDateTime activityTime) {
        if (activityTime != null) {
            return activityTime;
        }
        if (trip != null && trip.getGuide() != null && trip.getGuide().getGuideAt() != null) {
            return trip.getGuide().getGuideAt();
        }
        return OffsetDateTime.now();
    }

    private static LocalDate toLocalDate(OffsetDateTime dateTime) {
        return dateTime == null ? null : dateTime.atZoneSameInstant(ZONE).toLocalDate();
    }
}
