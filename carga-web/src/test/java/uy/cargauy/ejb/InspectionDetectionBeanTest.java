package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uy.cargauy.common.AccessDeniedException;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.InspectionDetectionService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.dto.InspectionCaseDto;
import uy.cargauy.ejb.client.GeoRoutingClientBean;
import uy.cargauy.ejb.client.GeoRoutingClientBean.GeoPoint;
import uy.cargauy.ejb.client.GeoRoutingClientBean.RouteResult;
import uy.cargauy.entity.Guide;
import uy.cargauy.entity.InspectionCase;
import uy.cargauy.entity.InspectionCaseAction;
import uy.cargauy.entity.InspectionParameter;
import uy.cargauy.entity.PeripheralNode;
import uy.cargauy.entity.PeripheralNodeType;
import uy.cargauy.entity.TrackingPosition;
import uy.cargauy.entity.Trip;
import uy.cargauy.entity.TripEvent;
import uy.cargauy.entity.TripEventType;
import uy.cargauy.entity.TripRoute;
import uy.cargauy.entity.Vehicle;
import uy.cargauy.entity.Weighing;

class InspectionDetectionBeanTest {

    private static final Long COMPANY_A = 1L;
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-07T12:00:00-03:00");

    private final AuthenticatedUser official = new AuthenticatedUser(
            10L, "10000010", "official@test.uy", true, List.of(Roles.OFFICIAL), null);
    private final AuthenticatedUser driver = new AuthenticatedUser(
            50L, "10000050", "driver@test.uy", true, List.of(Roles.DRIVER), COMPANY_A);

    private Map<Long, Vehicle> vehicles;
    private Map<Long, Trip> trips;
    private Map<Long, Weighing> weighings;
    private Map<Long, TrackingPosition> trackingPositions;
    private Map<UUID, TripEvent> tripEvents;
    private Map<Long, TripRoute> tripRoutes;
    private List<InspectionParameter> parameters;
    private Map<Long, InspectionCase> cases;
    private Map<Long, InspectionCaseAction> actions;
    private long nextCaseId;
    private long nextActionId;
    private long nextRouteId;

    private PeripheralNode scaleNode;
    private PeripheralNode trackingNode;
    private InspectionCaseBean caseBean;
    private InspectionDetectionBean detectionBean;

    @BeforeEach
    void setUp() {
        vehicles = new LinkedHashMap<>();
        trips = new LinkedHashMap<>();
        weighings = new LinkedHashMap<>();
        trackingPositions = new LinkedHashMap<>();
        tripEvents = new LinkedHashMap<>();
        tripRoutes = new LinkedHashMap<>();
        parameters = new ArrayList<>();
        cases = new LinkedHashMap<>();
        actions = new LinkedHashMap<>();
        nextCaseId = 1;
        nextActionId = 1;
        nextRouteId = 1;

        scaleNode = new PeripheralNode();
        scaleNode.setId(1L);
        scaleNode.setName("Peaje Pando");
        scaleNode.setNodeType(PeripheralNodeType.SCALE);
        scaleNode.setActive(true);

        trackingNode = new PeripheralNode();
        trackingNode.setId(2L);
        trackingNode.setName("Antena Ruta 5 km 40");
        trackingNode.setNodeType(PeripheralNodeType.TRACKING);
        trackingNode.setActive(true);

        EntityManager em = inMemoryEntityManager();
        caseBean = new InspectionCaseBean(em);
        detectionBean = new InspectionDetectionBean(em, caseBean);
    }

    // ==================================================================
    // CU-08: Detectar exceso de carga (OVERWEIGHT)
    // ==================================================================

    @Test
    @DisplayName("CU-08: Dispara caso OVERWEIGHT cuando el pesaje supera peso propio + capacidad de carga, y registra acción en inspection_case_action")
    void cu08TriggersWhenWeighingExceedsMaxAllowed() {
        Vehicle v = validVehicle(100L, "ATP 1234", "8000.00", "20000.00"); // max = 28000
        Trip activeTrip = activeTripWithGuide(1L, v);

        Weighing w = weighing(501L, v, activeTrip, "29500.00"); // exceso de 1500 kg

        List<InspectionCaseDto> detected = detectionBean.evaluateWeighing(official, w.getId());

        assertEquals(1, detected.size());
        InspectionCaseDto c = detected.get(0);
        assertEquals(InspectionDetectionService.CASE_TYPE_OVERWEIGHT, c.getCaseType());
        assertEquals("IN_RESPONSE_PERIOD", c.getStatus());
        assertEquals(v.getId(), c.getVehicleId());
        assertEquals(activeTrip.getId(), c.getTripId());
        assertEquals(w.getId(), c.getWeighingId());
        assertEquals("OVERWEIGHT:WEIGHING:501", c.getDedupKey());
        assertTrue(c.getEvidence().contains("29500.00"));
        assertTrue(c.getEvidence().contains("28000.00"));

        // Verifica pista de auditoría inmutable (inspection_case_action) sin usuario humano (R005)
        assertEquals(1, c.getActions().size());
        assertEquals(InspectionCaseBean.ACTION_CASE_DETECTED, c.getActions().get(0).getAction());
        assertNull(c.getActions().get(0).getPerformedByUserId());
    }

    @Test
    @DisplayName("CU-08: No dispara OVERWEIGHT cuando el pesaje está dentro de peso + capacidad (o dentro del umbral de tolerancia)")
    void cu08DoesNotTriggerWithinLimitOrTolerance() {
        Vehicle v = validVehicle(100L, "ATP 1234", "8000.00", "20000.00"); // max base = 28000
        Trip activeTrip = activeTripWithGuide(1L, v);

        // 1. Pesaje exacto en el límite (28000 kg) -> no dispara
        Weighing exact = weighing(502L, v, activeTrip, "28000.00");
        assertTrue(detectionBean.evaluateWeighing(official, exact.getId()).isEmpty());

        // 2. Pesaje de 28500 kg con parámetro OVERWEIGHT_TOLERANCE_KG = 1000 kg -> max permitido = 29000 -> no dispara
        InspectionParameter toleranceParam = new InspectionParameter();
        toleranceParam.setId(1L);
        toleranceParam.setKey(InspectionDetectionService.PARAM_OVERWEIGHT_TOLERANCE_KG);
        toleranceParam.setValue(new BigDecimal("1000.00"));
        toleranceParam.setUnit("kg");
        toleranceParam.setValidFrom(NOW.minusDays(5));
        parameters.add(toleranceParam);

        Weighing withinTolerance = weighing(503L, v, activeTrip, "28500.00");
        assertTrue(detectionBean.evaluateWeighing(official, withinTolerance.getId()).isEmpty());
        assertTrue(cases.isEmpty());
    }

    @Test
    @DisplayName("CU-08: Reprocesar el mismo pesaje con exceso no duplica el caso ni las acciones (R006 / AC008)")
    void cu08ReprocessingIsIdempotent() {
        Vehicle v = validVehicle(100L, "ATP 1234", "8000.00", "20000.00");
        Trip activeTrip = activeTripWithGuide(1L, v);
        Weighing w = weighing(504L, v, activeTrip, "31000.00");

        List<InspectionCaseDto> firstRun = detectionBean.evaluateWeighing(official, w.getId());
        List<InspectionCaseDto> secondRun = detectionBean.evaluateWeighing(official, w.getId());

        assertEquals(1, firstRun.size());
        assertEquals(1, secondRun.size());
        assertEquals(firstRun.get(0).getId(), secondRun.get(0).getId());
        assertEquals(1, cases.size());
        assertEquals(1, actions.size());
    }

    // ==================================================================
    // CU-09: Detectar vehículo sin habilitación vigente (EXPIRED_PERMIT)
    // ==================================================================

    @Test
    @DisplayName("CU-09: Dispara caso EXPIRED_PERMIT cuando un vehículo tiene ITV o permiso vencidos al registrar pesaje, tracking o evento de viaje")
    void cu09TriggersOnExpiredItvOrPermitAcrossActivities() {
        // Vehículo con ITV vencida ayer
        Vehicle expiredItvVehicle = validVehicle(101L, "ITV 0001", "8000.00", "20000.00");
        expiredItvVehicle.setItvExpirationAt(NOW.minusDays(1));
        Trip trip1 = activeTripWithGuide(10L, expiredItvVehicle);

        Weighing w = weighing(601L, expiredItvVehicle, trip1, "20000.00");
        List<InspectionCaseDto> fromWeighing = detectionBean.evaluateWeighing(official, w.getId());
        assertEquals(1, fromWeighing.size());
        assertEquals(InspectionDetectionService.CASE_TYPE_EXPIRED_PERMIT, fromWeighing.get(0).getCaseType());
        assertEquals("EXPIRED_PERMIT:VEHICLE:101:TRIP:10", fromWeighing.get(0).getDedupKey());
        assertTrue(fromWeighing.get(0).getEvidence().contains("ITV vencida"));

        // Vehículo con permiso vencido al registrar un evento de viaje del chofer
        Vehicle expiredPermitVehicle = validVehicle(102L, "PRM 0002", "8000.00", "20000.00");
        expiredPermitVehicle.setPermitExpirationAt(NOW.minusDays(5));
        Trip trip2 = activeTripWithGuide(11L, expiredPermitVehicle);

        UUID eventId = UUID.randomUUID();
        TripEvent startEvent = new TripEvent();
        startEvent.setId(eventId);
        startEvent.setTrip(trip2);
        startEvent.setEventType(TripEventType.TRIP_START);
        startEvent.setEventAt(NOW);
        tripEvents.put(eventId, startEvent);

        List<InspectionCaseDto> fromEvent = detectionBean.evaluateTripEvent(official, eventId);
        assertEquals(1, fromEvent.size());
        assertEquals(InspectionDetectionService.CASE_TYPE_EXPIRED_PERMIT, fromEvent.get(0).getCaseType());
        assertEquals("EXPIRED_PERMIT:VEHICLE:102:TRIP:11", fromEvent.get(0).getDedupKey());
        assertEquals(eventId, fromEvent.get(0).getTripEventId());
        assertTrue(fromEvent.get(0).getEvidence().contains("permiso nacional de circulacion"));
    }

    @Test
    @DisplayName("CU-09: No dispara EXPIRED_PERMIT cuando ITV y permiso están vigentes a la fecha del viaje")
    void cu09DoesNotTriggerWhenPermitAndItvAreValid() {
        Vehicle valid = validVehicle(103L, "VAL 1234", "8000.00", "20000.00");
        Trip activeTrip = activeTripWithGuide(12L, valid);

        UUID eventId = UUID.randomUUID();
        TripEvent startEvent = new TripEvent();
        startEvent.setId(eventId);
        startEvent.setTrip(activeTrip);
        startEvent.setEventType(TripEventType.TRIP_START);
        startEvent.setEventAt(NOW);
        tripEvents.put(eventId, startEvent);

        assertTrue(detectionBean.evaluateTripEvent(official, eventId).isEmpty());
        assertTrue(cases.isEmpty());
    }

    @Test
    @DisplayName("CU-09: Múltiples posiciones de tracking o eventos del mismo vehículo y viaje no duplican el caso; también detecta vencimiento ocurrido después de emitir la guía")
    void cu09ReprocessingAndMultipleActivitiesAreIdempotentPerVehicleAndTrip() {
        Vehicle expiredItv = validVehicle(104L, "ITV 9999", "8000.00", "20000.00");
        // Guía emitida hace 5 días cuando la ITV aún estaba vigente, pero la ITV venció ayer (antes de la actividad de hoy)
        expiredItv.setItvExpirationAt(NOW.minusDays(1));
        Trip activeTrip = activeTripWithGuide(13L, expiredItv);
        activeTrip.getGuide().setGuideAt(NOW.minusDays(5));

        UUID eventId = UUID.randomUUID();
        TripEvent event = new TripEvent();
        event.setId(eventId);
        event.setTrip(activeTrip);
        event.setEventType(TripEventType.TRIP_START);
        event.setEventAt(NOW);
        tripEvents.put(eventId, event);

        TrackingPosition pos1 = trackingPosition(810L, expiredItv, activeTrip, -34.85, -56.15);
        TrackingPosition pos2 = trackingPosition(811L, expiredItv, activeTrip, -34.86, -56.16);

        List<InspectionCaseDto> first = detectionBean.evaluateTripEvent(official, eventId);
        List<InspectionCaseDto> second = detectionBean.evaluateTrackingPosition(official, pos1.getId());
        List<InspectionCaseDto> third = detectionBean.evaluateTrackingPosition(official, pos2.getId());

        assertEquals(1, first.size());
        assertEquals(1, second.size());
        assertEquals(1, third.size());
        assertEquals(first.get(0).getId(), second.get(0).getId());
        assertEquals(first.get(0).getId(), third.get(0).getId());
        assertEquals(1, cases.size());
        assertEquals(1, actions.size());
    }

    // ==================================================================
    // CU-10: Detectar viaje sin guía (UNDECLARED_TRIP)
    // ==================================================================

    @Test
    @DisplayName("CU-10: Dispara caso UNDECLARED_TRIP cuando llega un pesaje o posición de tracking de un vehículo sin viaje en curso")
    void cu10TriggersWhenNoActiveTripWithGuide() {
        Vehicle v = validVehicle(105L, "SIN 0001", "8000.00", "20000.00");

        // 1. Pesaje sin viaje asignado (trip == null y sin viajes activos para ese vehículo)
        Weighing w = weighing(701L, v, null, "18000.00");
        List<InspectionCaseDto> fromWeighing = detectionBean.evaluateWeighing(official, w.getId());

        assertEquals(1, fromWeighing.size());
        assertEquals(InspectionDetectionService.CASE_TYPE_UNDECLARED_TRIP, fromWeighing.get(0).getCaseType());
        assertEquals("UNDECLARED_TRIP:VEHICLE:105:2026-11-07", fromWeighing.get(0).getDedupKey());
        assertEquals(1, fromWeighing.get(0).getActions().size());

        // 2. Posición de tracking de un vehículo cuyo único viaje ya había finalizado (TRIP_END anterior)
        Vehicle vFinished = validVehicle(106L, "FIN 0002", "8000.00", "20000.00");
        Trip finishedTrip = activeTripWithGuide(20L, vFinished);
        addTripEvent(finishedTrip, TripEventType.TRIP_START, NOW.minusHours(5));
        addTripEvent(finishedTrip, TripEventType.TRIP_END, NOW.minusHours(2));

        TrackingPosition pos = trackingPosition(801L, vFinished, null, -34.85, -56.15);
        List<InspectionCaseDto> fromTracking = detectionBean.evaluateTrackingPosition(official, pos.getId());

        assertEquals(1, fromTracking.size());
        assertEquals(InspectionDetectionService.CASE_TYPE_UNDECLARED_TRIP, fromTracking.get(0).getCaseType());
        assertEquals("UNDECLARED_TRIP:VEHICLE:106:2026-11-07", fromTracking.get(0).getDedupKey());
    }

    @Test
    @DisplayName("CU-10: No dispara UNDECLARED_TRIP cuando el vehículo tiene un viaje activo con guía válida (incluso si el pesaje no traía trip_id directo)")
    void cu10DoesNotTriggerWhenVehicleHasActiveTrip() {
        Vehicle v = validVehicle(107L, "ACT 1234", "8000.00", "20000.00");
        Trip activeTrip = activeTripWithGuide(21L, v);
        addTripEvent(activeTrip, TripEventType.TRIP_START, NOW.minusHours(1));

        // El pesaje llega desde la balanza solo por matrícula (sin trip_id directo), pero el motor encuentra el viaje activo del vehículo
        Weighing w = weighing(702L, v, null, "19000.00");
        TrackingPosition pos = trackingPosition(802L, v, null, -34.80, -56.10);

        assertTrue(detectionBean.evaluateWeighing(official, w.getId()).isEmpty());
        assertTrue(detectionBean.evaluateTrackingPosition(official, pos.getId()).isEmpty());
        assertTrue(cases.isEmpty());
    }

    @Test
    @DisplayName("CU-10: Múltiples posiciones de tracking y pesajes sin viaje del mismo vehículo en el mismo día no duplican el caso")
    void cu10ReprocessingAndMultiplePositionsSameDayAreIdempotent() {
        Vehicle v = validVehicle(108L, "DUP 1010", "8000.00", "20000.00");
        Weighing w = weighing(703L, v, null, "15000.00");
        TrackingPosition pos1 = trackingPosition(820L, v, null, -34.80, -56.10);
        TrackingPosition pos2 = trackingPosition(821L, v, null, -34.81, -56.11);

        List<InspectionCaseDto> first = detectionBean.evaluateWeighing(official, w.getId());
        List<InspectionCaseDto> second = detectionBean.evaluateTrackingPosition(official, pos1.getId());
        List<InspectionCaseDto> third = detectionBean.evaluateTrackingPosition(official, pos2.getId());

        assertEquals(1, first.size());
        assertEquals(1, second.size());
        assertEquals(1, third.size());
        assertEquals(first.get(0).getId(), second.get(0).getId());
        assertEquals(first.get(0).getId(), third.get(0).getId());
        assertEquals(1, cases.size());
        assertEquals(1, actions.size());
    }

    // ==================================================================
    // CU-18c: Detectar desvío de ruta (ROUTE_DEVIATION) con IDE y OSRM
    // ==================================================================

    @Test
    @DisplayName("CU-18c: No dispara ROUTE_DEVIATION cuando la posición está dentro del umbral y sí dispara cuando lo supera; cambiar el umbral aplica de inmediato")
    void cu18cTriggersWhenPositionExceedsRouteDeviationThresholdAndRespectsThresholdChanges() {
        Vehicle v = validVehicle(109L, "RUT 0101", "8000.00", "20000.00");
        Trip activeTrip = activeTripWithGuide(25L, v);
        addTripEvent(activeTrip, TripEventType.TRIP_START, NOW.minusHours(1));

        // Coordenadas en la guía (Ruta 1: Montevideo -> Colonia)
        activeTrip.getGuide().setOriginLat(-34.8833);
        activeTrip.getGuide().setOriginLon(-56.1667);
        activeTrip.getGuide().setDestinationLat(-34.4626);
        activeTrip.getGuide().setDestinationLon(-57.8398);

        List<GeoPoint> routePoints = List.of(
                new GeoPoint(-34.8833, -56.1667),
                new GeoPoint(-34.7611, -56.3775),
                new GeoPoint(-34.6750, -56.6180),
                new GeoPoint(-34.3375, -57.2314),
                new GeoPoint(-34.4626, -57.8398)
        );
        GeoRoutingClientBean fakeGeoClient = new GeoRoutingClientBean() {
            @Override
            public RouteResult fetchRoute(double oLat, double oLon, double dLat, double dLon) {
                return new RouteResult(
                        routePoints,
                        GeoRoutingClientBean.serializePolyline(routePoints),
                        new BigDecimal("177.500"));
            }
        };
        detectionBean = new InspectionDetectionBean(inMemoryEntityManager(), caseBean, fakeGeoClient);

        // Umbral inicial: 5.0 km
        InspectionParameter tolerance5Km = new InspectionParameter();
        tolerance5Km.setId(10L);
        tolerance5Km.setKey(InspectionDetectionService.PARAM_ROUTE_DEVIATION_TOLERANCE_KM);
        tolerance5Km.setValue(new BigDecimal("5.00"));
        tolerance5Km.setUnit("km");
        tolerance5Km.setValidFrom(NOW.minusDays(2));
        parameters.add(tolerance5Km);

        // 1. Posición sobre la ruta (Libertad, a ~0 km de la polilínea) -> dentro del umbral (no genera caso)
        TrackingPosition onRoute = trackingPosition(850L, v, activeTrip, -34.6750, -56.6180);
        assertTrue(detectionBean.evaluateTrackingPosition(official, onRoute.getId()).isEmpty());
        // Verifica que la polilínea quedó guardada en trip_route
        assertEquals(1, tripRoutes.size());

        // 2. Posición con leve desvío (~2.2 km al norte de Libertad: lat -34.6550) -> dentro del umbral de 5 km
        TrackingPosition slightDeviation = trackingPosition(851L, v, activeTrip, -34.6550, -56.6180);
        assertTrue(detectionBean.evaluateTrackingPosition(official, slightDeviation.getId()).isEmpty());
        assertTrue(cases.isEmpty());

        // 3. El administrador reduce el umbral vigente a 1.0 km (CU-18)
        tolerance5Km.setValidUntil(NOW.minusMinutes(5));
        InspectionParameter tolerance1Km = new InspectionParameter();
        tolerance1Km.setId(11L);
        tolerance1Km.setKey(InspectionDetectionService.PARAM_ROUTE_DEVIATION_TOLERANCE_KM);
        tolerance1Km.setValue(new BigDecimal("1.00"));
        tolerance1Km.setUnit("km");
        tolerance1Km.setValidFrom(NOW.minusMinutes(5));
        parameters.add(tolerance1Km);

        // Con el nuevo umbral de 1.0 km, la misma posición a ~2.2 km ahora genera caso ROUTE_DEVIATION
        List<InspectionCaseDto> detected = detectionBean.evaluateTrackingPosition(official, slightDeviation.getId());
        assertEquals(1, detected.size());
        InspectionCaseDto c = detected.get(0);
        assertEquals(InspectionDetectionService.CASE_TYPE_ROUTE_DEVIATION, c.getCaseType());
        assertEquals("ROUTE_DEVIATION:TRIP:25", c.getDedupKey());
        assertEquals(activeTrip.getId(), c.getTripId());
        assertEquals(slightDeviation.getId(), c.getTrackingPositionId());

        // 4. Otra posición aún más desviada en el mismo viaje (ej. San José / Ruta 3) no duplica el caso (1 por viaje)
        TrackingPosition furtherDeviation = trackingPosition(852L, v, activeTrip, -34.3375, -56.7136);
        List<InspectionCaseDto> secondRun = detectionBean.evaluateTrackingPosition(official, furtherDeviation.getId());
        assertEquals(1, secondRun.size());
        assertEquals(c.getId(), secondRun.get(0).getId());
        assertEquals(1, cases.size());
    }

    @Test
    @DisplayName("CU-18c (Modo degradado): Si IDE u OSRM fallan, la regla ROUTE_DEVIATION se saltea sin lanzar excepción")
    void cu18cDegradedModeSkipsWhenIdeOrOsrmFails() {
        Vehicle v = validVehicle(110L, "DEG 0180", "8000.00", "20000.00");
        Trip activeTrip = activeTripWithGuide(26L, v);
        addTripEvent(activeTrip, TripEventType.TRIP_START, NOW.minusHours(1));

        GeoRoutingClientBean failingGeoClient = new GeoRoutingClientBean() {
            @Override
            public GeoPoint geocodeAddress(String address) {
                return null; // Simula caída de IDE
            }

            @Override
            public RouteResult fetchRoute(double oLat, double oLon, double dLat, double dLon) {
                return null; // Simula caída de OSRM
            }
        };
        detectionBean = new InspectionDetectionBean(inMemoryEntityManager(), caseBean, failingGeoClient);

        TrackingPosition pos = trackingPosition(860L, v, activeTrip, -34.0000, -55.0000);
        List<InspectionCaseDto> result = detectionBean.evaluateTrackingPosition(official, pos.getId());
        assertTrue(result.isEmpty());
        assertTrue(cases.isEmpty());
    }

    // ==================================================================
    // Barrido completo (evaluateAllPending) para datos de prueba (F1)
    // ==================================================================

    @Test
    @DisplayName("evaluateAllPending evalúa los tres escenarios de F1 y al correrse dos veces no duplica casos; rechaza roles no autorizados (403)")
    void evaluateAllPendingHandlesAllScenariosIdempotently() {
        // Escenario 1 (CU-08): vehículo con viaje activo y pesaje con sobrepeso
        Vehicle vOverweight = validVehicle(201L, "F1A 0008", "8000.00", "20000.00");
        Trip t1 = activeTripWithGuide(31L, vOverweight);
        weighing(901L, vOverweight, t1, "32000.00");

        // Escenario 2 (CU-09): vehículo con ITV vencida y viaje activo
        Vehicle vExpired = validVehicle(202L, "F1B 0009", "8000.00", "20000.00");
        vExpired.setItvExpirationAt(NOW.minusDays(10));
        Trip t2 = activeTripWithGuide(32L, vExpired);
        addTripEvent(t2, TripEventType.TRIP_START, NOW);

        // Escenario 3 (CU-10): vehículo sin viaje y posición de tracking
        Vehicle vNoTrip = validVehicle(203L, "F1C 0010", "8000.00", "20000.00");
        trackingPosition(902L, vNoTrip, null, -34.90, -56.20);

        List<InspectionCaseDto> firstBatch = detectionBean.evaluateAllPending(official);
        List<InspectionCaseDto> secondBatch = detectionBean.evaluateAllPending(official);

        assertEquals(3, firstBatch.size());
        assertEquals(3, secondBatch.size());
        assertEquals(3, cases.size());
        assertEquals(3, actions.size());

        assertThrows(AccessDeniedException.class, () -> detectionBean.evaluateAllPending(driver));
        assertThrows(AccessDeniedException.class, () -> detectionBean.evaluateWeighing(driver, 901L));
        assertThrows(AccessDeniedException.class, () -> detectionBean.evaluateTrackingPosition(driver, 902L));
        assertThrows(AccessDeniedException.class, () -> detectionBean.evaluateTripEvent(driver, UUID.randomUUID()));
    }

    // ==================================================================
    // Helpers y EntityManager en memoria
    // ==================================================================

    private Vehicle validVehicle(Long id, String plate, String weight, String capacity) {
        Vehicle v = new Vehicle();
        v.setId(id);
        v.setCompanyId(COMPANY_A);
        v.setLicensePlate(plate);
        v.setBrand("Scania");
        v.setModel("R450");
        v.setWeight(new BigDecimal(weight));
        v.setLoadCapacity(new BigDecimal(capacity));
        v.setPermitNumber("PERM-" + id);
        v.setPermitStartAt(NOW.minusMonths(6));
        v.setPermitExpirationAt(NOW.plusMonths(6));
        v.setItvExpirationAt(NOW.plusMonths(6));
        vehicles.put(id, v);
        return v;
    }

    private Trip activeTripWithGuide(Long tripId, Vehicle vehicle) {
        Guide g = new Guide();
        g.setId(tripId * 10);
        g.setOrigin("Montevideo");
        g.setDestination("Rivera");
        g.setClientIndustry("Forestal");
        g.setCargoVolume(new BigDecimal("15000.00"));
        g.setGuideAt(NOW);

        Trip t = new Trip();
        t.setId(tripId);
        t.setGuide(g);
        t.setVehicle(vehicle);
        t.setManagedByUserId(10L);
        t.setDriverUserId(50L);
        trips.put(tripId, t);
        return t;
    }

    private void addTripEvent(Trip trip, TripEventType type, OffsetDateTime at) {
        UUID id = UUID.randomUUID();
        TripEvent e = new TripEvent();
        e.setId(id);
        e.setTrip(trip);
        e.setEventType(type);
        e.setEventAt(at);
        tripEvents.put(id, e);
    }

    private Weighing weighing(Long id, Vehicle vehicle, Trip trip, String recordedWeight) {
        Weighing w = new Weighing();
        w.setId(id);
        w.setPeripheralNode(scaleNode);
        w.setVehicle(vehicle);
        w.setTrip(trip);
        w.setTollName("Peaje Pando");
        w.setRecordedWeight(new BigDecimal(recordedWeight));
        w.setRecordedAt(NOW);
        weighings.put(id, w);
        return w;
    }

    private TrackingPosition trackingPosition(Long id, Vehicle vehicle, Trip trip, double lat, double lon) {
        TrackingPosition p = new TrackingPosition();
        p.setId(id);
        p.setPeripheralNode(trackingNode);
        p.setVehicle(vehicle);
        p.setTrip(trip);
        p.setLatitude(lat);
        p.setLongitude(lon);
        p.setRecordedAt(NOW);
        trackingPositions.put(id, p);
        return p;
    }

    private EntityManager inMemoryEntityManager() {
        return (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[] { EntityManager.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "find" -> {
                        Class<?> type = (Class<?>) args[0];
                        Object id = args[1];
                        if (type == Vehicle.class) yield vehicles.get(id);
                        if (type == Trip.class) yield trips.get(id);
                        if (type == Weighing.class) yield weighings.get(id);
                        if (type == TrackingPosition.class) yield trackingPositions.get(id);
                        if (type == TripEvent.class) yield tripEvents.get(id);
                        if (type == InspectionCase.class) yield cases.get(id);
                        yield null;
                    }
                    case "persist" -> {
                        Object entity = args[0];
                        if (entity instanceof InspectionCase ic) {
                            ic.setId(nextCaseId++);
                            cases.put(ic.getId(), ic);
                        } else if (entity instanceof InspectionCaseAction act) {
                            act.setId(nextActionId++);
                            actions.put(act.getId(), act);
                        } else if (entity instanceof TripRoute tr) {
                            tr.setId(nextRouteId++);
                            tripRoutes.put(tr.getTripId(), tr);
                        }
                        yield null;
                    }
                    case "flush" -> null;
                    case "createQuery" -> query((String) args[0]);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    @SuppressWarnings("unchecked")
    private TypedQuery<Object> query(String ql) {
        Map<String, Object> params = new HashMap<>();
        return (TypedQuery<Object>) Proxy.newProxyInstance(
                TypedQuery.class.getClassLoader(),
                new Class<?>[] { TypedQuery.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "setMaxResults" -> proxy;
                    case "setParameter" -> {
                        params.put((String) args[0], args[1]);
                        yield proxy;
                    }
                    case "getResultList" -> {
                        if (ql.contains("WHERE c.dedupKey = :dedupKey")) {
                            String key = (String) params.get("dedupKey");
                            yield cases.values().stream()
                                    .filter(c -> key != null && key.equals(c.getDedupKey()))
                                    .map(c -> (Object) c)
                                    .toList();
                        }
                        if (ql.contains("FROM InspectionCaseAction a")) {
                            Long caseId = (Long) params.get("caseId");
                            yield actions.values().stream()
                                    .filter(a -> a.getInspectionCase() != null && caseId.equals(a.getInspectionCase().getId()))
                                    .map(a -> (Object) a)
                                    .toList();
                        }
                        if (ql.contains("FROM InspectionResolution r")) {
                            yield List.of();
                        }
                        if (ql.contains("FROM TripRoute r WHERE r.trip.id = :tripId")) {
                            Long tripId = (Long) params.get("tripId");
                            TripRoute found = tripRoutes.get(tripId);
                            yield found != null ? List.of((Object) found) : List.of();
                        }
                        if (ql.contains("FROM InspectionParameter p")) {
                            String key = (String) params.get("key");
                            yield parameters.stream()
                                    .filter(p -> key != null && key.equals(p.getKey()))
                                    .sorted(Comparator.comparing(InspectionParameter::getValidFrom).reversed())
                                    .map(p -> (Object) p)
                                    .toList();
                        }
                        if (ql.contains("FROM Trip t WHERE t.vehicle.id = :vehicleId")) {
                            Long vehicleId = (Long) params.get("vehicleId");
                            yield trips.values().stream()
                                    .filter(t -> t.getVehicle() != null && vehicleId.equals(t.getVehicle().getId()))
                                    .sorted(Comparator.comparing(Trip::getId).reversed())
                                    .map(t -> (Object) t)
                                    .toList();
                        }
                        if (ql.contains("FROM TripEvent e WHERE e.trip.id = :tripId")) {
                            Long tripId = (Long) params.get("tripId");
                            yield tripEvents.values().stream()
                                    .filter(e -> e.getTrip() != null && tripId.equals(e.getTrip().getId()))
                                    .sorted(Comparator.comparing(TripEvent::getEventAt))
                                    .map(e -> (Object) e)
                                    .toList();
                        }
                        if (ql.contains("SELECT w FROM Weighing w")) {
                            yield weighings.values().stream().map(w -> (Object) w).toList();
                        }
                        if (ql.contains("SELECT p FROM TrackingPosition p")) {
                            yield trackingPositions.values().stream().map(p -> (Object) p).toList();
                        }
                        if (ql.contains("SELECT e FROM TripEvent e")) {
                            yield tripEvents.values().stream().map(e -> (Object) e).toList();
                        }
                        yield List.of();
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
