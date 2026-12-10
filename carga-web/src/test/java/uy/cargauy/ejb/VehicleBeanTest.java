package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import jakarta.persistence.TypedQuery;
import uy.cargauy.common.AccessDeniedException;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.VehicleDto;
import uy.cargauy.entity.Vehicle;

class VehicleBeanTest {

    private static final ZoneId ZONE = ZoneId.of("America/Montevideo");
    private static final Long MY_COMPANY = 1L;
    private static final Long OTHER_COMPANY = 2L;

    private final AuthenticatedUser responsible = user(10L, Roles.RESPONSIBLE, MY_COMPANY);
    private final AuthenticatedUser otherResponsible = user(20L, Roles.RESPONSIBLE, OTHER_COMPANY);

    // "Base de datos" en memoria
    private Map<Long, Vehicle> vehicles;
    private boolean failNextPersistWithUniqueViolation;
    private boolean failNextFlushWithUniqueViolation;
    private Set<Long> vehiclesWithTrips;
    private long nextId;

    private VehicleBean bean;

    @BeforeEach
    void setUp() {
        vehicles = new LinkedHashMap<>();
        vehiclesWithTrips = new HashSet<>();
        nextId = 1;
        bean = new VehicleBean(inMemoryEntityManager());
    }

    // ------------------------------------------------------------------
    // Alta
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Alta valida: id generado, matricula en mayusculas y empresa tomada del token")
    void createValidVehicle() {
        VehicleDto created = bean.create(responsible, validVehicle(" sab 1234 "));

        assertNotNull(created.getId());
        assertEquals("SAB 1234", created.getPlate());
        assertEquals(MY_COMPANY, vehicles.get(created.getId()).getCompanyId());
        assertEquals(today().toString(), created.getPermitStartOn()); // sin inicio de permiso: hoy
    }

    @Test
    @DisplayName("Peso y capacidad se redondean a 2 decimales")
    void roundsAmountsToTwoDecimals() {
        VehicleDto data = validVehicle("SAB 1234");
        data.setWeight(new BigDecimal("8.126"));

        VehicleDto created = bean.create(responsible, data);

        assertEquals(new BigDecimal("8.13"), created.getWeight());
    }

    @Test
    @DisplayName("Rechaza una matricula repetida, aunque sea de otra empresa (409 PLATE_ALREADY_EXISTS)")
    void rejectsDuplicatePlate() {
        bean.create(otherResponsible, validVehicle("SAB 1234"));

        ServiceException e = assertThrows(ServiceException.class,
                () -> bean.create(responsible, validVehicle("sab 1234")));

        assertEquals(ServiceException.Type.CONFLICT, e.getType());
        assertEquals("PLATE_ALREADY_EXISTS", e.getCode());
    }

    @Test
    @DisplayName("Rechaza dar de alta un vehiculo con la ITV vencida (400)")
    void rejectsExpiredItvOnCreate() {
        VehicleDto data = validVehicle("SAB 1234");
        data.setItvExpiresOn(today().minusDays(1).toString());

        assertValidationError(() -> bean.create(responsible, data));
        assertTrue(vehicles.isEmpty());
    }

    @Test
    @DisplayName("Rechaza un permiso que vence antes de empezar (400)")
    void rejectsPermitEndingBeforeStart() {
        VehicleDto data = validVehicle("SAB 1234");
        data.setPermitStartOn(today().plusDays(10).toString());
        data.setPermitExpiresOn(today().plusDays(5).toString());

        assertValidationError(() -> bean.create(responsible, data));
    }

    @Test
    @DisplayName("Rechaza datos invalidos: cuerpo vacio, campo en blanco, peso no positivo, fecha mal formada (400)")
    void rejectsInvalidData() {
        VehicleDto blankBrand = validVehicle("AAA 1111");
        blankBrand.setBrand("   ");
        VehicleDto zeroWeight = validVehicle("BBB 2222");
        zeroWeight.setWeight(BigDecimal.ZERO);
        VehicleDto badDate = validVehicle("CCC 3333");
        badDate.setItvExpiresOn("30/06/2027");

        assertValidationError(() -> bean.create(responsible, null));
        assertValidationError(() -> bean.create(responsible, blankBrand));
        assertValidationError(() -> bean.create(responsible, zeroWeight));
        assertValidationError(() -> bean.create(responsible, badDate));
        assertTrue(vehicles.isEmpty());
    }

    // ------------------------------------------------------------------
    // Listado
    // ------------------------------------------------------------------

    @Test
    @DisplayName("El listado devuelve solo los vehiculos de la empresa del usuario, ordenados por matricula")
    void listsOnlyOwnCompanyVehicles() {
        bean.create(responsible, validVehicle("ZZZ 9999"));
        bean.create(responsible, validVehicle("AAA 1111"));
        bean.create(otherResponsible, validVehicle("OTR 5555"));

        List<String> plates = bean.list(responsible).stream().map(VehicleDto::getPlate).toList();

        assertEquals(List.of("AAA 1111", "ZZZ 9999"), plates);
    }

    // ------------------------------------------------------------------
    // Edicion
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Editar con la misma matricula no choca consigo mismo, y permite mantener fechas vencidas")
    void updateKeepsPlateAndAllowsExpiredDates() {
        Long id = bean.create(responsible, validVehicle("SAB 1234")).getId();

        VehicleDto changes = validVehicle("SAB 1234");
        changes.setBrand("Scania");
        changes.setItvExpiresOn(today().minusDays(30).toString());

        VehicleDto updated = bean.update(responsible, id, changes);

        assertEquals("Scania", updated.getBrand());
        assertEquals(today().minusDays(30).toString(), updated.getItvExpiresOn());
    }

    @Test
    @DisplayName("No se puede editar ni borrar un vehiculo de otra empresa (404)")
    void cannotTouchOtherCompanyVehicle() {
        Long otherId = bean.create(otherResponsible, validVehicle("OTR 5555")).getId();

        ServiceException onUpdate = assertThrows(ServiceException.class,
                () -> bean.update(responsible, otherId, validVehicle("OTR 5555")));
        ServiceException onDelete = assertThrows(ServiceException.class,
                () -> bean.delete(responsible, otherId));

        assertEquals(ServiceException.Type.NOT_FOUND, onUpdate.getType());
        assertEquals(ServiceException.Type.NOT_FOUND, onDelete.getType());
        assertTrue(vehicles.containsKey(otherId));
    }

    // ------------------------------------------------------------------
    // Baja
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Borrar un vehiculo sin viajes lo elimina")
    void deletesVehicleWithoutTrips() {
        Long id = bean.create(responsible, validVehicle("SAB 1234")).getId();

        bean.delete(responsible, id);

        assertFalse(vehicles.containsKey(id));
    }

    @Test
    @DisplayName("No se puede borrar un vehiculo con viajes (409 VEHICLE_HAS_TRIPS)")
    void cannotDeleteVehicleWithTrips() {
        Long id = bean.create(responsible, validVehicle("SAB 1234")).getId();
        vehiclesWithTrips.add(id);

        ServiceException e = assertThrows(ServiceException.class, () -> bean.delete(responsible, id));

        assertEquals(ServiceException.Type.CONFLICT, e.getType());
        assertEquals("VEHICLE_HAS_TRIPS", e.getCode());
        assertTrue(vehicles.containsKey(id));
    }

    // ------------------------------------------------------------------
    // Autorizacion
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Solo un RESPONSIBLE con empresa puede usar el servicio (403)")
    void requiresResponsibleWithCompany() {
        AuthenticatedUser driver = user(30L, Roles.DRIVER, MY_COMPANY);
        AuthenticatedUser noCompany = user(40L, Roles.RESPONSIBLE, null);

        assertThrows(AccessDeniedException.class, () -> bean.list(driver));
        assertThrows(AccessDeniedException.class, () -> bean.create(noCompany, validVehicle("SAB 1234")));
        assertThrows(AccessDeniedException.class, () -> bean.list(null));
    }

    // ------------------------------------------------------------------
    // Ayudantes
    // ------------------------------------------------------------------

    private static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    private static AuthenticatedUser user(Long id, String role, Long companyId) {
        return new AuthenticatedUser(id, "1000000" + id, "user" + id + "@test.uy", true, List.of(role), companyId);
    }

    /** Un vehiculo valido; cada test cambia solo lo que quiere probar. */
    private static VehicleDto validVehicle(String plate) {
        VehicleDto dto = new VehicleDto();
        dto.setPlate(plate);
        dto.setBrand("Volvo");
        dto.setModel("FH");
        dto.setWeight(new BigDecimal("8.20"));
        dto.setCapacity(new BigDecimal("25.00"));
        dto.setPermit("P-001");
        dto.setItvExpiresOn(today().plusYears(1).toString());
        dto.setPermitExpiresOn(today().plusYears(1).toString());
        return dto;
    }

    private static void assertValidationError(Executable action) {
        ServiceException e = assertThrows(ServiceException.class, action);
        assertEquals(ServiceException.Type.VALIDATION, e.getType());
    }
    
    @Test
    @DisplayName("Si la base rechaza la matricula por duplicada (alta simultanea), responde 409 y no 500")
    void uniqueViolationFromDatabaseBecomesConflict() {
        failNextPersistWithUniqueViolation = true;

        ServiceException e = assertThrows(ServiceException.class,
                () -> bean.create(responsible, validVehicle("SAB 1234")));

        assertEquals(ServiceException.Type.CONFLICT, e.getType());
        assertEquals("PLATE_ALREADY_EXISTS", e.getCode());
    }
    @Test
    @DisplayName("Si la base rechaza la matricula al editar (modificacion simultanea), responde 409 y no 500")
    void uniqueViolationOnUpdateBecomesConflict() {
        Long id = bean.create(responsible, validVehicle("SAB 1234")).getId();

        failNextFlushWithUniqueViolation = true;

        ServiceException e = assertThrows(ServiceException.class,
                () -> bean.update(responsible, id, validVehicle("NEW 9999")));

        assertEquals(ServiceException.Type.CONFLICT, e.getType());
        assertEquals("PLATE_ALREADY_EXISTS", e.getCode());
    }  

    // ------------------------------------------------------------------
    // EntityManager falso (en memoria)
    // ------------------------------------------------------------------

    /** Responde las llamadas que hace VehicleBean usando los Map de arriba. */
    private EntityManager inMemoryEntityManager() {
        return (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[] { EntityManager.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "find" -> vehicles.get(args[1]);
                    case "persist" -> {
                        if (failNextPersistWithUniqueViolation) {
                            throw new PersistenceException("duplicate key",
                                    new SQLException("duplicate key value violates unique constraint", "23505"));
                        }                    	
                        Vehicle vehicle = (Vehicle) args[0];
                        vehicle.setId(nextId++);
                        vehicles.put(vehicle.getId(), vehicle);
                        yield null;
                    }
                    case "remove" -> {
                        vehicles.remove(((Vehicle) args[0]).getId());
                        yield null;
                    }
                    case "flush" -> {
                        if (failNextFlushWithUniqueViolation) {
                            throw new PersistenceException("duplicate key",
                                    new SQLException("duplicate key value violates unique constraint", "23505"));
                        }
                        yield null;
                    }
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
                    case "setParameter" -> {
                        params.put((String) args[0], args[1]);
                        yield proxy;
                    }
                    case "getResultStream" -> results(ql, params).stream();
                    case "getResultList" -> results(ql, params);
                    case "getSingleResult" -> results(ql, params).get(0);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    /** Simula las tres consultas de VehicleBean. */
    private List<Object> results(String ql, Map<String, Object> params) {
        if (ql.contains("count(t)")) {                // delete: ¿el vehiculo tiene viajes?
            return List.of(vehiclesWithTrips.contains(params.get("vehicleId")) ? 1L : 0L);
        }
        if (ql.contains("select v.id")) {             // matricula unica
            return vehicles.values().stream()
                    .filter(v -> v.getLicensePlate().equals(params.get("plate")))
                    .map(v -> (Object) v.getId())
                    .toList();
        }
        return vehicles.values().stream()             // listado por empresa
                .filter(v -> v.getCompanyId().equals(params.get("companyId")))
                .sorted(Comparator.comparing(Vehicle::getLicensePlate))
                .map(v -> (Object) v)
                .toList();
    }
}