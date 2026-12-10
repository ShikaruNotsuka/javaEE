package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.ws.rs.core.SecurityContext;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uy.cargauy.common.AccessDeniedException;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.InspectionDetectionService;
import uy.cargauy.common.InspectionParameterService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.InspectionCaseDto;
import uy.cargauy.common.dto.InspectionParameterDto;
import uy.cargauy.common.dto.InspectionParameterHistoryDto;
import uy.cargauy.common.dto.InspectionParameterUpdateDto;
import uy.cargauy.entity.AppUser;
import uy.cargauy.entity.AuditLog;
import uy.cargauy.entity.Guide;
import uy.cargauy.entity.InspectionCase;
import uy.cargauy.entity.InspectionCaseAction;
import uy.cargauy.entity.InspectionParameter;
import uy.cargauy.entity.PeripheralNode;
import uy.cargauy.entity.PeripheralNodeType;
import uy.cargauy.entity.Trip;
import uy.cargauy.entity.Vehicle;
import uy.cargauy.entity.Weighing;
import uy.cargauy.web.AdminInspectionParameterResource;
import uy.cargauy.web.security.AuthenticatedPrincipal;

class InspectionParameterBeanTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-14T12:00:00-03:00");

    private final AuthenticatedUser admin = new AuthenticatedUser(
            1L, "10000001", "admin@cargauy.uy", true, List.of(Roles.ADMINISTRATOR), null);
    private final AuthenticatedUser official = new AuthenticatedUser(
            10L, "10000010", "official@cargauy.uy", true, List.of(Roles.OFFICIAL), null);
    private final AuthenticatedUser authority = new AuthenticatedUser(
            20L, "20000020", "authority@cargauy.uy", true, List.of(Roles.AUTHORITY), null);
    private final AuthenticatedUser responsible = new AuthenticatedUser(
            30L, "30000030", "responsible@cargauy.uy", true, List.of(Roles.RESPONSIBLE), 1L);

    private Map<Long, AppUser> users;
    private List<InspectionParameter> parameters;
    private List<AuditLog> auditLogs;
    private Map<Long, Vehicle> vehicles;
    private Map<Long, Trip> trips;
    private Map<Long, Weighing> weighings;
    private Map<Long, InspectionCase> cases;
    private Map<Long, InspectionCaseAction> actions;

    private long nextParamId;
    private long nextAuditId;
    private long nextCaseId;
    private long nextActionId;

    private InspectionParameterBean parameterBean;
    private AdminInspectionParameterResource resource;
    private InspectionCaseBean caseBean;
    private InspectionDetectionBean detectionBean;

    @BeforeEach
    void setUp() {
        users = new LinkedHashMap<>();
        parameters = new ArrayList<>();
        auditLogs = new ArrayList<>();
        vehicles = new LinkedHashMap<>();
        trips = new LinkedHashMap<>();
        weighings = new LinkedHashMap<>();
        cases = new LinkedHashMap<>();
        actions = new LinkedHashMap<>();

        nextParamId = 1;
        nextAuditId = 1;
        nextCaseId = 1;
        nextActionId = 1;

        AppUser adminEntity = new AppUser();
        adminEntity.setId(admin.getId());
        adminEntity.setNationalId(admin.getNationalId());
        adminEntity.setEmail(admin.getEmail());
        adminEntity.setActive(true);
        users.put(adminEntity.getId(), adminEntity);

        EntityManager em = inMemoryEntityManager();
        parameterBean = new InspectionParameterBean(em);
        resource = new AdminInspectionParameterResource(parameterBean);
        caseBean = new InspectionCaseBean(em);
        detectionBean = new InspectionDetectionBean(em, caseBean);
    }

    @Test
    @DisplayName("CU-18a: listParameters devuelve los dos parámetros con sus rangos (0..45000 kg y 0..571 km) y valor por defecto 0")
    void listParametersReturnsBothConfiguredSpecsWithDefaults() {
        List<InspectionParameterDto> list = resource.listParameters(securityContextFor(admin));

        assertEquals(3, list.size());
        assertEquals(0, list.get(2).getValue().compareTo(BigDecimal.TEN));

        InspectionParameterDto overweight = list.get(0);
        assertEquals(InspectionParameterService.PARAM_OVERWEIGHT_TOLERANCE_KG, overweight.getKey());
        assertEquals("kg", overweight.getUnit());
        assertEquals(0, overweight.getValue().compareTo(BigDecimal.ZERO));
        assertEquals(0, overweight.getMinValue().compareTo(BigDecimal.ZERO));
        assertEquals(0, overweight.getMaxValue().compareTo(new BigDecimal("45000")));
        assertTrue(overweight.getHistory().isEmpty());

        InspectionParameterDto routeDeviation = list.get(1);
        assertEquals(InspectionParameterService.PARAM_ROUTE_DEVIATION_TOLERANCE_KM, routeDeviation.getKey());
        assertEquals("km", routeDeviation.getUnit());
        assertEquals(0, routeDeviation.getValue().compareTo(BigDecimal.ZERO));
        assertEquals(0, routeDeviation.getMinValue().compareTo(BigDecimal.ZERO));
        assertEquals(0, routeDeviation.getMaxValue().compareTo(new BigDecimal("571")));
        assertTrue(routeDeviation.getHistory().isEmpty());
    }

    @Test
    @DisplayName("CU-18a: updateParameter cierra la fila vigente, inserta una nueva sin editar filas viejas y registra en audit_log")
    void updateParameterVersionedHistoryAndAuditLog() {
        // Primer cambio: 0 -> 1500 kg
        InspectionParameterDto firstUpdate = resource.updateParameter(
                InspectionParameterService.PARAM_OVERWEIGHT_TOLERANCE_KG,
                new InspectionParameterUpdateDto(new BigDecimal("1500")),
                securityContextFor(admin));

        assertEquals(0, firstUpdate.getValue().compareTo(new BigDecimal("1500")));
        assertEquals(admin.getId(), firstUpdate.getChangedByUserId());
        assertEquals(admin.getEmail(), firstUpdate.getChangedByEmail());
        assertEquals(1, firstUpdate.getHistory().size());
        assertTrue(firstUpdate.getHistory().get(0).isActive());
        assertNull(firstUpdate.getHistory().get(0).getValidUntil());
        assertEquals(0, firstUpdate.getHistory().get(0).getPreviousValue().compareTo(BigDecimal.ZERO));

        OffsetDateTime firstValidFrom = parameters.get(0).getValidFrom();

        // Segundo cambio: 1500 -> 800 kg
        InspectionParameterDto secondUpdate = resource.updateParameter(
                InspectionParameterService.PARAM_OVERWEIGHT_TOLERANCE_KG,
                new InspectionParameterUpdateDto(new BigDecimal("800")),
                securityContextFor(admin));

        assertEquals(0, secondUpdate.getValue().compareTo(new BigDecimal("800")));
        assertEquals(2, parameters.size());

        // La primera fila quedó cerrada (validUntil != null) pero su valor (1500) y validFrom original no se editaron
        InspectionParameter closedRow = parameters.get(0);
        assertEquals(0, closedRow.getValue().compareTo(new BigDecimal("1500")));
        assertEquals(firstValidFrom, closedRow.getValidFrom());
        assertNotNull(closedRow.getValidUntil());
        assertFalse(closedRow.getValidUntil().isBefore(closedRow.getValidFrom()));

        // La segunda fila es la vigente (validUntil == null)
        InspectionParameter activeRow = parameters.get(1);
        assertEquals(0, activeRow.getValue().compareTo(new BigDecimal("800")));
        assertNull(activeRow.getValidUntil());
        assertEquals(closedRow.getValidUntil(), activeRow.getValidFrom());

        // Historial ordenado del más reciente al más antiguo con previousValue
        List<InspectionParameterHistoryDto> history = secondUpdate.getHistory();
        assertEquals(2, history.size());
        assertTrue(history.get(0).isActive());
        assertEquals(0, history.get(0).getValue().compareTo(new BigDecimal("800")));
        assertEquals(0, history.get(0).getPreviousValue().compareTo(new BigDecimal("1500")));
        assertFalse(history.get(1).isActive());
        assertEquals(0, history.get(1).getValue().compareTo(new BigDecimal("1500")));
        assertEquals(0, history.get(1).getPreviousValue().compareTo(BigDecimal.ZERO));

        // Verifica registro en audit_log con usuario, valor viejo y valor nuevo
        assertEquals(2, auditLogs.size());
        AuditLog secondAudit = auditLogs.get(1);
        assertEquals(InspectionParameterBean.AUDIT_ACTION_PARAMETER_UPDATED, secondAudit.getAction());
        assertEquals(InspectionParameterBean.AUDIT_ENTITY_PARAMETER, secondAudit.getEntityType());
        assertEquals(admin.getEmail(), secondAudit.getPerformedBy());
        assertTrue(secondAudit.getDetails().contains("1500"));
        assertTrue(secondAudit.getDetails().contains("800"));
        assertTrue(secondAudit.getDetails().contains(admin.getEmail()));
    }

    @Test
    @DisplayName("CU-18a: Valida rangos (exceso de carga 0..45000 kg; desvío de ruta 0..571 km) devolviendo 400 fuera de rango")
    void validatesRangesReturning400WhenOutOfBounds() {
        // Exceso de carga: límites válidos (0 y 45000)
        assertEquals(0, parameterBean.updateParameter(
                admin,
                InspectionParameterService.PARAM_OVERWEIGHT_TOLERANCE_KG,
                new InspectionParameterUpdateDto(BigDecimal.ZERO)).getValue().compareTo(BigDecimal.ZERO));
        assertEquals(0, parameterBean.updateParameter(
                admin,
                InspectionParameterService.PARAM_OVERWEIGHT_TOLERANCE_KG,
                new InspectionParameterUpdateDto(new BigDecimal("45000"))).getValue().compareTo(new BigDecimal("45000")));

        // Exceso de carga: fuera de rango (< 0 y > 45000) -> 400
        ServiceException negativeOverweight = assertThrows(ServiceException.class, () ->
                parameterBean.updateParameter(
                        admin,
                        InspectionParameterService.PARAM_OVERWEIGHT_TOLERANCE_KG,
                        new InspectionParameterUpdateDto(new BigDecimal("-1"))));
        assertEquals(ServiceException.Type.VALIDATION, negativeOverweight.getType());
        assertEquals("PARAMETER_OUT_OF_RANGE", negativeOverweight.getCode());

        ServiceException excessiveOverweight = assertThrows(ServiceException.class, () ->
                parameterBean.updateParameter(
                        admin,
                        InspectionParameterService.PARAM_OVERWEIGHT_TOLERANCE_KG,
                        new InspectionParameterUpdateDto(new BigDecimal("45000.01"))));
        assertEquals(ServiceException.Type.VALIDATION, excessiveOverweight.getType());
        assertEquals("PARAMETER_OUT_OF_RANGE", excessiveOverweight.getCode());

        // Desvío de ruta: límites válidos (0 y 571)
        assertEquals(0, parameterBean.updateParameter(
                admin,
                InspectionParameterService.PARAM_ROUTE_DEVIATION_TOLERANCE_KM,
                new InspectionParameterUpdateDto(BigDecimal.ZERO)).getValue().compareTo(BigDecimal.ZERO));
        assertEquals(0, parameterBean.updateParameter(
                admin,
                InspectionParameterService.PARAM_ROUTE_DEVIATION_TOLERANCE_KM,
                new InspectionParameterUpdateDto(new BigDecimal("571"))).getValue().compareTo(new BigDecimal("571")));

        // Desvío de ruta: fuera de rango (< 0 y > 571) -> 400
        ServiceException negativeDeviation = assertThrows(ServiceException.class, () ->
                parameterBean.updateParameter(
                        admin,
                        InspectionParameterService.PARAM_ROUTE_DEVIATION_TOLERANCE_KM,
                        new InspectionParameterUpdateDto(new BigDecimal("-0.1"))));
        assertEquals(ServiceException.Type.VALIDATION, negativeDeviation.getType());
        assertEquals("PARAMETER_OUT_OF_RANGE", negativeDeviation.getCode());

        ServiceException excessiveDeviation = assertThrows(ServiceException.class, () ->
                parameterBean.updateParameter(
                        admin,
                        InspectionParameterService.PARAM_ROUTE_DEVIATION_TOLERANCE_KM,
                        new InspectionParameterUpdateDto(new BigDecimal("571.01"))));
        assertEquals(ServiceException.Type.VALIDATION, excessiveDeviation.getType());
        assertEquals("PARAMETER_OUT_OF_RANGE", excessiveDeviation.getCode());

        // Valor nulo -> 400; clave inexistente -> 404
        ServiceException nullValue = assertThrows(ServiceException.class, () ->
                parameterBean.updateParameter(
                        admin,
                        InspectionParameterService.PARAM_OVERWEIGHT_TOLERANCE_KG,
                        new InspectionParameterUpdateDto(null)));
        assertEquals(ServiceException.Type.VALIDATION, nullValue.getType());

        ServiceException unknownKey = assertThrows(ServiceException.class, () ->
                parameterBean.updateParameter(
                        admin,
                        "UNKNOWN_PARAM",
                        new InspectionParameterUpdateDto(BigDecimal.TEN)));
        assertEquals(ServiceException.Type.NOT_FOUND, unknownKey.getType());

        AuthenticatedUser missingAdmin = new AuthenticatedUser(
                999L, "99999999", "missing-admin@test.uy", true, List.of(Roles.ADMINISTRATOR), null);
        ServiceException missingUser = assertThrows(ServiceException.class, () ->
                parameterBean.updateParameter(
                        missingAdmin,
                        InspectionParameterService.PARAM_OVERWEIGHT_TOLERANCE_KG,
                        new InspectionParameterUpdateDto(new BigDecimal("100"))));
        assertEquals(ServiceException.Type.NOT_FOUND, missingUser.getType());
    }

    @Test
    @DisplayName("CU-18a: Con un umbral más bajo, un pesaje que antes no generaba caso en CU-08 ahora lo genera sin redesplegar")
    void loweringThresholdCausesWeighingToTriggerOverweightCaseImmediately() {
        // Vehículo con tara 8000 kg + capacidad 20000 kg = 28000 kg base
        Vehicle vehicle = new Vehicle();
        vehicle.setId(100L);
        vehicle.setCompanyId(1L);
        vehicle.setLicensePlate("PRM 1808");
        vehicle.setBrand("Scania");
        vehicle.setModel("R450");
        vehicle.setWeight(new BigDecimal("8000.00"));
        vehicle.setLoadCapacity(new BigDecimal("20000.00"));
        vehicle.setPermitNumber("PNC-1808");
        vehicle.setPermitStartAt(NOW.minusMonths(2));
        vehicle.setPermitExpirationAt(NOW.plusMonths(6));
        vehicle.setItvExpirationAt(NOW.plusMonths(6));
        vehicles.put(vehicle.getId(), vehicle);

        Guide guide = new Guide();
        guide.setId(50L);
        guide.setOrigin("Montevideo");
        guide.setDestination("Salto");
        guide.setClientIndustry("Granos");
        guide.setCargoVolume(new BigDecimal("19000.00"));
        guide.setGuideAt(NOW);

        Trip trip = new Trip();
        trip.setId(5L);
        trip.setGuide(guide);
        trip.setVehicle(vehicle);
        trip.setManagedByUserId(30L);
        trip.setDriverUserId(40L);
        trips.put(trip.getId(), trip);

        PeripheralNode scaleNode = new PeripheralNode();
        scaleNode.setId(1L);
        scaleNode.setName("Balanza Ruta 3");
        scaleNode.setNodeType(PeripheralNodeType.SCALE);
        scaleNode.setActive(true);

        // Pesaje de 29500 kg (1500 kg por encima de la base de 28000 kg)
        Weighing weighing = new Weighing();
        weighing.setId(700L);
        weighing.setPeripheralNode(scaleNode);
        weighing.setVehicle(vehicle);
        weighing.setTrip(trip);
        weighing.setTollName("Peaje Ruta 3");
        weighing.setRecordedWeight(new BigDecimal("29500.00"));
        weighing.setRecordedAt(NOW);
        weighings.put(weighing.getId(), weighing);

        // 1. El administrador configura tolerancia de 2000 kg -> máximo permitido = 30000 kg
        parameterBean.updateParameter(
                admin,
                InspectionParameterService.PARAM_OVERWEIGHT_TOLERANCE_KG,
                new InspectionParameterUpdateDto(new BigDecimal("2000")));

        // El pesaje de 29500 kg NO genera caso con tolerancia de 2000 kg
        List<InspectionCaseDto> beforeLowering = detectionBean.evaluateWeighing(official, weighing.getId());
        assertTrue(beforeLowering.isEmpty());
        assertTrue(cases.isEmpty());

        // 2. El administrador baja el umbral a 500 kg -> máximo permitido = 28500 kg
        parameterBean.updateParameter(
                admin,
                InspectionParameterService.PARAM_OVERWEIGHT_TOLERANCE_KG,
                new InspectionParameterUpdateDto(new BigDecimal("500")));

        // 3. Sin redesplegar, al evaluar el pesaje ahora SÍ genera el caso OVERWEIGHT
        List<InspectionCaseDto> afterLowering = detectionBean.evaluateWeighing(official, weighing.getId());
        assertEquals(1, afterLowering.size());
        assertEquals(InspectionDetectionService.CASE_TYPE_OVERWEIGHT, afterLowering.get(0).getCaseType());
        assertTrue(afterLowering.get(0).getEvidence().contains("tolerancia 500"));
    }

    @Test
    @DisplayName("CU-18a: Solo ADMINISTRATOR puede consultar o modificar parámetros (403 para OFFICIAL, AUTHORITY, RESPONSIBLE o anónimo)")
    void onlyAdministratorCanListGetOrUpdateParameters() {
        for (AuthenticatedUser unauthorized : List.of(official, authority, responsible)) {
            assertThrows(AccessDeniedException.class, () ->
                    parameterBean.listParameters(unauthorized));
            assertThrows(AccessDeniedException.class, () ->
                    parameterBean.getParameter(unauthorized, InspectionParameterService.PARAM_OVERWEIGHT_TOLERANCE_KG));
            assertThrows(AccessDeniedException.class, () ->
                    parameterBean.updateParameter(
                            unauthorized,
                            InspectionParameterService.PARAM_OVERWEIGHT_TOLERANCE_KG,
                            new InspectionParameterUpdateDto(BigDecimal.TEN)));
        }
        assertThrows(AccessDeniedException.class, () -> parameterBean.listParameters(null));
    }

    private SecurityContext securityContextFor(AuthenticatedUser user) {
        return new SecurityContext() {
            @Override
            public Principal getUserPrincipal() {
                return user != null ? new AuthenticatedPrincipal(user) : null;
            }

            @Override
            public boolean isUserInRole(String role) {
                return user != null && user.hasRole(role);
            }

            @Override
            public boolean isSecure() {
                return true;
            }

            @Override
            public String getAuthenticationScheme() {
                return "BEARER";
            }
        };
    }

    private EntityManager inMemoryEntityManager() {
        return (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[]{EntityManager.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "find" -> {
                        Class<?> type = (Class<?>) args[0];
                        Object id = args[1];
                        if (type == AppUser.class) yield users.get(id);
                        if (type == Vehicle.class) yield vehicles.get(id);
                        if (type == Trip.class) yield trips.get(id);
                        if (type == Weighing.class) yield weighings.get(id);
                        if (type == InspectionCase.class) yield cases.get(id);
                        yield null;
                    }
                    case "persist" -> {
                        Object entity = args[0];
                        if (entity instanceof InspectionParameter p) {
                            p.setId(nextParamId++);
                            parameters.add(p);
                        } else if (entity instanceof AuditLog log) {
                            log.setId(nextAuditId++);
                            auditLogs.add(log);
                        } else if (entity instanceof InspectionCase ic) {
                            ic.setId(nextCaseId++);
                            cases.put(ic.getId(), ic);
                        } else if (entity instanceof InspectionCaseAction act) {
                            act.setId(nextActionId++);
                            actions.put(act.getId(), act);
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
                new Class<?>[]{TypedQuery.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "setMaxResults" -> proxy;
                    case "setParameter" -> {
                        params.put((String) args[0], args[1]);
                        yield proxy;
                    }
                    case "getResultList" -> {
                        if (ql.contains("FROM InspectionParameter p")) {
                            String key = (String) params.get("key");
                            yield parameters.stream()
                                    .filter(p -> key != null && key.equals(p.getKey()))
                                    .sorted(Comparator.comparing(InspectionParameter::getValidFrom).reversed()
                                            .thenComparing(InspectionParameter::getId, Comparator.reverseOrder()))
                                    .map(p -> (Object) p)
                                    .toList();
                        }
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
                        if (ql.contains("FROM TripEvent e WHERE e.trip.id = :tripId")) {
                            yield List.of();
                        }
                        yield List.of();
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
