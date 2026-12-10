package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import jakarta.annotation.security.RolesAllowed;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import jakarta.persistence.TypedQuery;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uy.cargauy.common.AccessDeniedException;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.InspectionCaseCreateDto;
import uy.cargauy.common.dto.InspectionCaseDto;
import uy.cargauy.common.dto.InspectionCaseResolveDto;
import uy.cargauy.entity.AppUser;
import uy.cargauy.entity.Company;
import uy.cargauy.entity.Guide;
import uy.cargauy.entity.InspectionCase;
import uy.cargauy.entity.InspectionCaseAction;
import uy.cargauy.entity.InspectionResolution;
import uy.cargauy.entity.PeripheralNode;
import uy.cargauy.entity.PeripheralNodeType;
import uy.cargauy.entity.TrackingPosition;
import uy.cargauy.entity.Trip;
import uy.cargauy.entity.TripEvent;
import uy.cargauy.entity.TripEventType;
import uy.cargauy.entity.Vehicle;
import uy.cargauy.entity.Weighing;
import uy.cargauy.web.InspectionCaseResource;

class InspectionCaseBeanTest {

    private static final Long COMPANY_A = 1L;
    private static final Long COMPANY_B = 2L;

    private final AuthenticatedUser official = user(10L, Roles.OFFICIAL, null);
    private final AuthenticatedUser authority = user(20L, Roles.AUTHORITY, null);
    private final AuthenticatedUser responsibleA = user(30L, Roles.RESPONSIBLE, COMPANY_A);
    private final AuthenticatedUser responsibleB = user(40L, Roles.RESPONSIBLE, COMPANY_B);
    private final AuthenticatedUser driver = user(50L, Roles.DRIVER, COMPANY_A);
    private final AuthenticatedUser admin = user(60L, Roles.ADMINISTRATOR, null);

    private Map<Long, AppUser> users;
    private Map<Long, Company> companies;
    private Map<Long, Vehicle> vehicles;
    private Map<Long, Trip> trips;
    private Map<Long, Weighing> weighings;
    private Map<Long, TrackingPosition> trackingPositions;
    private Map<UUID, TripEvent> tripEvents;
    private Map<Long, InspectionCase> cases;
    private Map<Long, InspectionCaseAction> actions;
    private Map<Long, InspectionResolution> resolutions;
    private long nextCaseId;
    private long nextActionId;
    private long nextResolutionId;
    private boolean simulateRaceDuplicateKeyOnPersist;
    private boolean simulateRaceResolutionDuplicateKeyOnPersist;

    private InspectionCaseBean bean;

    @BeforeEach
    void setUp() {
        users = new LinkedHashMap<>();
        companies = new LinkedHashMap<>();
        vehicles = new LinkedHashMap<>();
        trips = new LinkedHashMap<>();
        weighings = new LinkedHashMap<>();
        trackingPositions = new LinkedHashMap<>();
        tripEvents = new LinkedHashMap<>();
        cases = new LinkedHashMap<>();
        actions = new LinkedHashMap<>();
        resolutions = new LinkedHashMap<>();
        nextCaseId = 1;
        nextActionId = 1;
        nextResolutionId = 1;
        simulateRaceDuplicateKeyOnPersist = false;
        simulateRaceResolutionDuplicateKeyOnPersist = false;

        AppUser officialEntity = new AppUser();
        try {
            java.lang.reflect.Field idField = AppUser.class.getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(officialEntity, official.getId());
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
        officialEntity.setEmail(official.getEmail());
        officialEntity.setNationalId(official.getNationalId());
        officialEntity.setActive(true);
        users.put(officialEntity.getId(), officialEntity);

        Company companyA = new Company();
        companyA.setId(COMPANY_A);
        companyA.setRegistrationNumber("210000000019");
        companyA.setLegalName("Transportes del Sur S.A.");
        companyA.setTradeName("TransSur");
        companyA.setAddress("Ruta 5 km 28");
        companyA.setActive(true);
        companies.put(companyA.getId(), companyA);

        Company companyB = new Company();
        companyB.setId(COMPANY_B);
        companyB.setRegistrationNumber("210000000027");
        companyB.setLegalName("Logistica Norte S.R.L.");
        companyB.setTradeName("LogiNorte");
        companyB.setAddress("Ruta 3 km 90");
        companyB.setActive(true);
        companies.put(companyB.getId(), companyB);

        Vehicle vehicleA = new Vehicle();
        vehicleA.setId(100L);
        vehicleA.setCompanyId(COMPANY_A);
        vehicleA.setCompany(companyA);
        vehicleA.setLicensePlate("ATP 1234");
        vehicleA.setBrand("Scania");
        vehicleA.setModel("R450");
        vehicleA.setPermitNumber("PNC-2026-100");
        vehicleA.setWeight(new BigDecimal("8000.00"));
        vehicleA.setLoadCapacity(new BigDecimal("20000.00"));
        vehicles.put(vehicleA.getId(), vehicleA);

        Vehicle vehicleB = new Vehicle();
        vehicleB.setId(200L);
        vehicleB.setCompanyId(COMPANY_B);
        vehicleB.setCompany(companyB);
        vehicleB.setLicensePlate("OTR 9999");
        vehicleB.setBrand("Volvo");
        vehicleB.setModel("FH");
        vehicleB.setPermitNumber("PNC-2026-200");
        vehicleB.setWeight(new BigDecimal("7500.00"));
        vehicleB.setLoadCapacity(new BigDecimal("18000.00"));
        vehicles.put(vehicleB.getId(), vehicleB);

        Guide guide = new Guide();
        guide.setId(70L);
        guide.setOrigin("Montevideo");
        guide.setDestination("Rivera");
        guide.setClientIndustry("Forestal");
        guide.setCargoVolume(new BigDecimal("19500.00"));
        guide.setGuideAt(OffsetDateTime.now().minusHours(3));

        Trip trip = new Trip();
        trip.setId(300L);
        trip.setGuide(guide);
        trip.setVehicle(vehicleA);
        trip.setDriverUserId(50L);
        trip.setStatus("IN_PROGRESS");
        trips.put(trip.getId(), trip);

        PeripheralNode scaleNode = new PeripheralNode();
        scaleNode.setId(1L);
        scaleNode.setName("Peaje Pando");
        scaleNode.setNodeType(PeripheralNodeType.SCALE);
        scaleNode.setActive(true);

        Weighing weighing = new Weighing();
        weighing.setId(500L);
        weighing.setPeripheralNode(scaleNode);
        weighing.setVehicle(vehicleA);
        weighing.setLicensePlate("ATP 1234");
        weighing.setTollName("Peaje Pando");
        weighing.setRecordedWeight(new BigDecimal("31500.00"));
        weighing.setRecordedAt(OffsetDateTime.now());
        weighings.put(weighing.getId(), weighing);

        PeripheralNode gpsNode = new PeripheralNode();
        gpsNode.setId(2L);
        gpsNode.setName("Nodo GPS Sur");
        gpsNode.setNodeType(PeripheralNodeType.TRACKING);
        gpsNode.setActive(true);

        TrackingPosition pos = new TrackingPosition();
        pos.setId(600L);
        pos.setPeripheralNode(gpsNode);
        pos.setVehicle(vehicleA);
        pos.setTrip(trip);
        pos.setLatitude(-34.85);
        pos.setLongitude(-56.12);
        pos.setRecordedAt(OffsetDateTime.now());
        trackingPositions.put(pos.getId(), pos);

        TripEvent tripEvent = new TripEvent();
        tripEvent.setId(UUID.randomUUID());
        tripEvent.setTrip(trip);
        tripEvent.setEventType(TripEventType.INCIDENT);
        tripEvent.setEventAt(OffsetDateTime.now());
        tripEvent.setIncidentDescription("Control en ruta");
        tripEvents.put(tripEvent.getId(), tripEvent);

        bean = new InspectionCaseBean(inMemoryEntityManager());
    }

    @Test
    @DisplayName("Detección automática (actor == null): crea caso DETECTED y acción en inspection_case_action con performedByUser nulo")
    void automaticDetectionCreatesCaseAndSystemAction() {
        InspectionCaseCreateDto dto = new InspectionCaseCreateDto();
        dto.setVehicleId(100L);
        dto.setWeighingId(500L);
        dto.setCaseType("OVERWEIGHT");
        dto.setEvidence("Peso registrado 31500 kg supera maximo permitido 28000 kg");

        InspectionCaseDto created = bean.createOrGetCase(null, dto);

        assertNotNull(created.getId());
        assertEquals("OVERWEIGHT", created.getCaseType());
        assertEquals("IN_RESPONSE_PERIOD", created.getStatus());
        assertEquals("OVERWEIGHT:WEIGHING:500", created.getDedupKey());
        assertEquals(500L, created.getWeighingId());
        assertEquals(1, created.getActions().size());
        assertEquals(InspectionCaseBean.ACTION_CASE_DETECTED, created.getActions().get(0).getAction());
        assertNull(created.getActions().get(0).getPerformedByUserId());
    }

    @Test
    @DisplayName("Idempotencia ante reprocesamiento: el mismo hecho (pesaje o dedupKey) no duplica el caso ni las acciones")
    void reprocessingSameFactDoesNotDuplicateCase() {
        InspectionCaseCreateDto dto = new InspectionCaseCreateDto();
        dto.setVehicleId(100L);
        dto.setWeighingId(500L);
        dto.setCaseType("OVERWEIGHT");
        dto.setEvidence("Exceso de peso en Peaje Pando");

        InspectionCaseDto first = bean.createOrGetCase(null, dto);
        InspectionCaseDto second = bean.createOrGetCase(null, dto);

        assertEquals(first.getId(), second.getId());
        assertEquals(1, cases.size());
        assertEquals(1, actions.size());
        assertEquals(1, second.getActions().size());
    }

    @Test
    @DisplayName("Si dos hilos insertan el mismo dedupKey simultáneamente (SQLState 23505), recupera el existente sin fallar")
    void concurrentDuplicateKeyReturnsExistingCase() {
        InspectionCase existing = new InspectionCase();
        existing.setId(99L);
        existing.setVehicle(vehicles.get(100L));
        existing.setCaseType("OVERWEIGHT");
        existing.setDedupKey("OVERWEIGHT:WEIGHING:500");
        existing.setOriginatedAt(OffsetDateTime.now());
        cases.put(existing.getId(), existing);

        simulateRaceDuplicateKeyOnPersist = true;

        InspectionCaseCreateDto dto = new InspectionCaseCreateDto();
        dto.setVehicleId(100L);
        dto.setWeighingId(500L);
        dto.setCaseType("OVERWEIGHT");

        InspectionCaseDto result = bean.createOrGetCase(null, dto);
        assertEquals(99L, result.getId());
    }

    @Test
    @DisplayName("Un funcionario u autoridad puede crear y consultar todos los casos; un responsable solo ve los de su empresa")
    void listAndGetRespectCompanyIsolationAndRoles() {
        InspectionCaseCreateDto caseA = new InspectionCaseCreateDto();
        caseA.setVehicleId(100L);
        caseA.setCaseType("EXPIRED_ITV");
        caseA.setDedupKey("EXPIRED_ITV:VEHICLE:100:2026-11-06");
        caseA.setEvidence("ITV vencida");
        InspectionCaseDto createdA = bean.createOrGetCase(official, caseA);

        InspectionCaseCreateDto caseB = new InspectionCaseCreateDto();
        caseB.setVehicleId(200L);
        caseB.setCaseType("NO_ACTIVE_TRIP");
        caseB.setDedupKey("NO_ACTIVE_TRIP:VEHICLE:200:2026-11-06");
        caseB.setEvidence("Pesaje sin viaje asignado");
        InspectionCaseDto createdB = bean.createOrGetCase(null, caseB);

        // Funcionario y Autoridad ven ambos
        assertEquals(2, bean.listCases(official, null, null, null).size());
        assertEquals(2, bean.listCases(authority, "IN_RESPONSE_PERIOD", null, null).size());
        assertEquals(1, bean.listCases(authority, "IN_RESPONSE_PERIOD", "EXPIRED_ITV", null).size());

        // Responsable A solo ve el caso del vehículo de su empresa
        List<InspectionCaseDto> listRespA = bean.listCases(responsibleA, null, null, null);
        assertEquals(1, listRespA.size());
        assertEquals(createdA.getId(), listRespA.get(0).getId());

        // Responsable A no puede acceder al detalle del caso de la empresa B (403)
        assertThrows(AccessDeniedException.class, () -> bean.getCase(responsibleA, createdB.getId()));

        // Un chofer no puede listar ni crear casos (403)
        assertThrows(AccessDeniedException.class, () -> bean.listCases(driver, null, null, null));
        assertThrows(AccessDeniedException.class, () -> bean.createOrGetCase(driver, caseA));
    }

    @Test
    @DisplayName("Validaciones de datos y filtros: rechaza vehículo inexistente (404) y estado inválido (400)")
    void validatesInputsAndFilters() {
        InspectionCaseCreateDto missingVehicle = new InspectionCaseCreateDto();
        missingVehicle.setVehicleId(999L);
        missingVehicle.setCaseType("OVERWEIGHT");

        ServiceException notFound = assertThrows(ServiceException.class,
                () -> bean.createOrGetCase(null, missingVehicle));
        assertEquals(ServiceException.Type.NOT_FOUND, notFound.getType());

        ServiceException badStatus = assertThrows(ServiceException.class,
                () -> bean.listCases(official, "UNKNOWN_STATUS", null, null));
        assertEquals("INVALID_STATUS", badStatus.getCode());
    }

    @Test
    @DisplayName("CU-23a: confirmar un caso lo pasa a CONFIRMED, guarda inspection_resolution y agrega acción CASE_CONFIRMED")
    void confirmCaseRegistersResolutionAndAction() {
        InspectionCaseCreateDto createDto = new InspectionCaseCreateDto();
        createDto.setVehicleId(100L);
        createDto.setTripId(300L);
        createDto.setWeighingId(500L);
        createDto.setCaseType("OVERWEIGHT");
        createDto.setEvidence("Exceso de peso verificado en balanza Pando");
        InspectionCaseDto created = bean.createOrGetCase(null, createDto);

        cases.get(created.getId()).setDeadlineAt(OffsetDateTime.now().minusSeconds(1));
        InspectionCaseDto confirmed = bean.confirmCase(
                official,
                created.getId(),
                "Se constata exceso de 3500 kg en ticket de balanza #500.");

        assertEquals("CONFIRMED", confirmed.getStatus());
        assertNotNull(confirmed.getResolution());
        assertEquals("CONFIRMED", confirmed.getResolution().getStatus());
        assertEquals(official.getId(), confirmed.getResolution().getResolvedByUserId());
        assertEquals(official.getEmail(), confirmed.getResolution().getResolvedByEmail());
        assertEquals(official.getEmail(), confirmed.getResolution().getResolvedByName());
        assertEquals("Se constata exceso de 3500 kg en ticket de balanza #500.", confirmed.getResolution().getReason());
        assertNotNull(confirmed.getResolution().getResolvedAt());

        assertEquals(2, confirmed.getActions().size());
        assertEquals(InspectionCaseBean.ACTION_CASE_CONFIRMED, confirmed.getActions().get(1).getAction());
        assertEquals(official.getId(), confirmed.getActions().get(1).getPerformedByUserId());
        assertEquals(official.getEmail(), confirmed.getActions().get(1).getPerformedByEmail());
        assertEquals("Se constata exceso de 3500 kg en ticket de balanza #500.", confirmed.getActions().get(1).getGrounds());
    }

    @Test
    @DisplayName("CU-23a: desestimar un caso (con o sin motivo explícito) lo pasa a DISMISSED y registra resolución y acción")
    void dismissCaseRegistersResolutionAndActionWithOptionalReason() {
        InspectionCaseCreateDto createDto = new InspectionCaseCreateDto();
        createDto.setVehicleId(100L);
        createDto.setTrackingPositionId(600L);
        createDto.setCaseType("UNDECLARED_TRIP");
        createDto.setEvidence("Posicion GPS sin viaje activo");
        InspectionCaseDto created = bean.createOrGetCase(null, createDto);

        InspectionCaseDto dismissed = bean.dismissCase(official, created.getId(), null);

        assertEquals("DISMISSED", dismissed.getStatus());
        assertNotNull(dismissed.getResolution());
        assertEquals("DISMISSED", dismissed.getResolution().getStatus());
        assertEquals(official.getId(), dismissed.getResolution().getResolvedByUserId());
        assertNotNull(dismissed.getResolution().getReason());
        assertEquals(2, dismissed.getActions().size());
        assertEquals(InspectionCaseBean.ACTION_CASE_DISMISSED, dismissed.getActions().get(1).getAction());
    }

    @Test
    @DisplayName("CU-23a: resolver dos veces el mismo caso (o en colisión concurrente 23505) devuelve 409 CASE_ALREADY_RESOLVED")
    void resolvingTwiceOrConcurrentlyThrows409CaseAlreadyResolved() {
        InspectionCaseCreateDto createDto = new InspectionCaseCreateDto();
        createDto.setVehicleId(100L);
        createDto.setWeighingId(500L);
        createDto.setCaseType("OVERWEIGHT");
        InspectionCaseDto created = bean.createOrGetCase(null, createDto);

        cases.get(created.getId()).setDeadlineAt(OffsetDateTime.now().minusSeconds(1));
        bean.confirmCase(official, created.getId(), "Confirmado en primera revision");

        ServiceException secondConfirm = assertThrows(ServiceException.class,
                () -> bean.confirmCase(official, created.getId(), "Segundo intento"));
        assertEquals(ServiceException.Type.CONFLICT, secondConfirm.getType());
        assertEquals(InspectionCaseBean.ERROR_CASE_ALREADY_RESOLVED, secondConfirm.getCode());

        ServiceException dismissAfterConfirm = assertThrows(ServiceException.class,
                () -> bean.dismissCase(official, created.getId(), "Intento de desestimar"));
        assertEquals(ServiceException.Type.CONFLICT, dismissAfterConfirm.getType());
        assertEquals(InspectionCaseBean.ERROR_CASE_ALREADY_RESOLVED, dismissAfterConfirm.getCode());

        // Simulación de carrera entre dos funcionarios sobre un caso todavía en DETECTED
        InspectionCaseCreateDto raceDto = new InspectionCaseCreateDto();
        raceDto.setVehicleId(200L);
        raceDto.setCaseType("EXPIRED_PERMIT");
        raceDto.setDedupKey("EXPIRED_PERMIT:RACE:200");
        InspectionCaseDto raceCase = bean.createOrGetCase(null, raceDto);

        simulateRaceResolutionDuplicateKeyOnPersist = true;
        ServiceException raceConflict = assertThrows(ServiceException.class,
                () -> bean.dismissCase(official, raceCase.getId(), "Colision concurrente"));
        assertEquals(ServiceException.Type.CONFLICT, raceConflict.getType());
        assertEquals(InspectionCaseBean.ERROR_CASE_ALREADY_RESOLVED, raceConflict.getCode());
    }

    @Test
    @DisplayName("CU-23a: solo OFFICIAL puede confirmar o desestimar (validado en EJB y en anotaciones del Resource); motivo > 1000 da 400")
    void onlyOfficialCanResolveAndReasonLengthIsValidated() throws NoSuchMethodException {
        InspectionCaseCreateDto createDto = new InspectionCaseCreateDto();
        createDto.setVehicleId(100L);
        createDto.setWeighingId(500L);
        createDto.setCaseType("OVERWEIGHT");
        InspectionCaseDto created = bean.createOrGetCase(null, createDto);

        for (AuthenticatedUser nonOfficial : List.of(authority, responsibleA, driver, admin)) {
            assertThrows(AccessDeniedException.class,
                    () -> bean.confirmCase(nonOfficial, created.getId(), "Intento no autorizado"));
            assertThrows(AccessDeniedException.class,
                    () -> bean.dismissCase(nonOfficial, created.getId(), "Intento no autorizado"));
        }

        String tooLongReason = "x".repeat(1001);
        ServiceException badReason = assertThrows(ServiceException.class,
                () -> bean.confirmCase(official, created.getId(), tooLongReason));
        assertEquals(ServiceException.Type.VALIDATION, badReason.getType());

        RolesAllowed confirmRoles = InspectionCaseResource.class
                .getMethod("confirmCase", Long.class, InspectionCaseResolveDto.class, jakarta.ws.rs.core.SecurityContext.class)
                .getAnnotation(RolesAllowed.class);
        RolesAllowed dismissRoles = InspectionCaseResource.class
                .getMethod("dismissCase", Long.class, InspectionCaseResolveDto.class, jakarta.ws.rs.core.SecurityContext.class)
                .getAnnotation(RolesAllowed.class);
        assertNotNull(confirmRoles);
        assertNotNull(dismissRoles);
        assertEquals(Set.of(Roles.OFFICIAL), Set.of(confirmRoles.value()));
        assertEquals(Set.of(Roles.OFFICIAL), Set.of(dismissRoles.value()));
    }

    @Test
    @DisplayName("CU-23a: si el funcionario del token no existe en la base, lanza ServiceException NOT_FOUND")
    void resolveMissingOfficialUserThrowsNotFound() {
        InspectionCaseCreateDto createDto = new InspectionCaseCreateDto();
        createDto.setVehicleId(100L);
        createDto.setWeighingId(500L);
        createDto.setCaseType("OVERWEIGHT");
        InspectionCaseDto created = bean.createOrGetCase(null, createDto);

        cases.get(created.getId()).setDeadlineAt(OffsetDateTime.now().minusSeconds(1));
        AuthenticatedUser missingOfficial = user(999L, Roles.OFFICIAL, null);
        ServiceException ex = assertThrows(ServiceException.class,
                () -> bean.confirmCase(missingOfficial, created.getId(), "Intento con usuario inexistente"));
        assertEquals(ServiceException.Type.NOT_FOUND, ex.getType());
    }

    @Test
    @DisplayName("CU-23a: GET /inspection-cases/{id} devuelve evidencia estructurada (pesaje, posición o evento), vehículo, empresa, viaje y resolución")
    void getCaseReturnsFullEvidenceContextAndResolution() {
        UUID eventId = tripEvents.keySet().iterator().next();
        InspectionCaseCreateDto createDto = new InspectionCaseCreateDto();
        createDto.setVehicleId(100L);
        createDto.setTripId(300L);
        createDto.setWeighingId(500L);
        createDto.setTrackingPositionId(600L);
        createDto.setTripEventId(eventId);
        createDto.setCaseType("OVERWEIGHT");
        createDto.setEvidence("Evidencia integral");
        InspectionCaseDto created = bean.createOrGetCase(null, createDto);

        cases.get(created.getId()).setDeadlineAt(OffsetDateTime.now().minusSeconds(1));
        bean.confirmCase(official, created.getId(), "Confirmado con toda la evidencia");

        InspectionCaseDto detail = bean.getCase(official, created.getId());
        assertEquals("CONFIRMED", detail.getStatus());
        assertEquals("TransSur", detail.getCompanyName());

        assertNotNull(detail.getVehicle());
        assertEquals("ATP 1234", detail.getVehicle().getLicensePlate());
        assertEquals("Scania", detail.getVehicle().getBrand());

        assertNotNull(detail.getCompany());
        assertEquals("210000000019", detail.getCompany().getRegistrationNumber());
        assertEquals("Transportes del Sur S.A.", detail.getCompany().getLegalName());

        assertNotNull(detail.getTrip());
        assertEquals(300L, detail.getTrip().getId());
        assertEquals("Montevideo", detail.getTrip().getOrigin());
        assertEquals("Rivera", detail.getTrip().getDestination());

        assertNotNull(detail.getWeighing());
        assertEquals(500L, detail.getWeighing().getId());
        assertEquals("Peaje Pando", detail.getWeighing().getTollName());
        assertEquals(new BigDecimal("31500.00"), detail.getWeighing().getRecordedWeight());

        assertNotNull(detail.getTrackingPosition());
        assertEquals(600L, detail.getTrackingPosition().getId());
        assertEquals("Nodo GPS Sur", detail.getTrackingPosition().getNodeName());

        assertNotNull(detail.getTripEvent());
        assertEquals(eventId, detail.getTripEvent().getId());
        assertEquals("INCIDENT", detail.getTripEvent().getEventType());

        assertNotNull(detail.getResolution());
        assertEquals("Confirmado con toda la evidencia", detail.getResolution().getReason());
        assertEquals(official.getEmail(), detail.getResolution().getResolvedByEmail());
    }

    private static AuthenticatedUser user(Long id, String role, Long companyId) {
        return new AuthenticatedUser(id, "1000000" + id, "user" + id + "@test.uy", true, List.of(role), companyId);
    }

    private EntityManager inMemoryEntityManager() {
        final boolean[] firstLookupSkippedForRace = { false };
        return (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[] { EntityManager.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "find" -> {
                        Class<?> type = (Class<?>) args[0];
                        Object id = args[1];
                        if (type == Vehicle.class) yield vehicles.get(id);
                        if (type == Company.class) yield companies.get(id);
                        if (type == Trip.class) yield trips.get(id);
                        if (type == Weighing.class) yield weighings.get(id);
                        if (type == TrackingPosition.class) yield trackingPositions.get(id);
                        if (type == TripEvent.class) yield tripEvents.get(id);
                        if (type == AppUser.class) yield users.get(id);
                        if (type == InspectionCase.class) yield cases.get(id);
                        yield null;
                    }
                    case "persist" -> {
                        Object entity = args[0];
                        if (entity instanceof InspectionCase ic) {
                            if (simulateRaceDuplicateKeyOnPersist) {
                                simulateRaceDuplicateKeyOnPersist = false;
                                throw new PersistenceException("duplicate key",
                                        new SQLException("duplicate key value violates unique constraint", "23505"));
                            }
                            ic.setId(nextCaseId++);
                            cases.put(ic.getId(), ic);
                        } else if (entity instanceof InspectionCaseAction act) {
                            act.setId(nextActionId++);
                            actions.put(act.getId(), act);
                        } else if (entity instanceof InspectionResolution res) {
                            if (simulateRaceResolutionDuplicateKeyOnPersist) {
                                simulateRaceResolutionDuplicateKeyOnPersist = false;
                                throw new PersistenceException("duplicate key on inspection_resolution",
                                        new SQLException("duplicate key value violates unique constraint", "23505"));
                            }
                            res.setId(nextResolutionId++);
                            resolutions.put(res.getId(), res);
                        }
                        yield null;
                    }
                    case "flush" -> null;
                    case "createQuery" -> query((String) args[0], firstLookupSkippedForRace);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    @SuppressWarnings("unchecked")
    private TypedQuery<Object> query(String ql, boolean[] firstLookupSkippedForRace) {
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
                            if (simulateRaceDuplicateKeyOnPersist && !firstLookupSkippedForRace[0]) {
                                firstLookupSkippedForRace[0] = true;
                                yield List.of();
                            }
                            String key = (String) params.get("dedupKey");
                            yield cases.values().stream()
                                    .filter(c -> key != null && key.equals(c.getDedupKey()))
                                    .map(c -> (Object) c)
                                    .toList();
                        }
                        if (ql.contains("FROM InspectionCase c JOIN FETCH c.vehicle")) {
                            Long companyIdParam = (Long) params.get("companyId");
                            Object statusParam = params.get("status");
                            String caseTypeParam = (String) params.get("caseType");
                            Long vehicleIdParam = (Long) params.get("vehicleId");

                            yield cases.values().stream()
                                    .filter(c -> companyIdParam == null
                                            || (c.getVehicle() != null && companyIdParam.equals(c.getVehicle().getCompanyId())))
                                    .filter(c -> statusParam == null || statusParam.equals(c.getStatus()))
                                    .filter(c -> caseTypeParam == null || caseTypeParam.equalsIgnoreCase(c.getCaseType()))
                                    .filter(c -> vehicleIdParam == null
                                            || (c.getVehicle() != null && vehicleIdParam.equals(c.getVehicle().getId())))
                                    .sorted(Comparator.comparing(InspectionCase::getId).reversed())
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
                            if (ql.contains("IN :caseIds")) {
                                @SuppressWarnings("unchecked")
                                List<Long> caseIds = (List<Long>) params.get("caseIds");
                                yield resolutions.values().stream()
                                        .filter(r -> r.getInspectionCase() != null
                                                && caseIds != null
                                                && caseIds.contains(r.getInspectionCase().getId()))
                                        .map(r -> (Object) r)
                                        .toList();
                            }
                            Long caseId = (Long) params.get("caseId");
                            yield resolutions.values().stream()
                                    .filter(r -> r.getInspectionCase() != null && caseId.equals(r.getInspectionCase().getId()))
                                    .map(r -> (Object) r)
                                    .toList();
                        }
                        yield List.of();
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
