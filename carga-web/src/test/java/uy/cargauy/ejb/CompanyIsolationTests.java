package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import uy.cargauy.common.AccessDeniedException;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.TripCreateDto;
import uy.cargauy.common.dto.TripDto;
import uy.cargauy.entity.AppUser;
import uy.cargauy.entity.Company;
import uy.cargauy.entity.Guide;
import uy.cargauy.entity.Trip;
import uy.cargauy.entity.Vehicle;
import uy.cargauy.security.PasswordService;

/**
 * Q1: casos mínimos de autorización a nivel de EJB (documento de roles, sección 9).
 * Un responsable de la empresa A no ve ni usa vehículos, choferes ni viajes de la empresa B,
 * y el signup no da roles. Las reglas se prueban en el EJB porque es donde se validan.
 */
class CompanyIsolationTests {

    private static final ZoneId ZONE = ZoneId.of("America/Montevideo");
    private static final Long COMPANY_A = 1L;
    private static final Long COMPANY_B = 2L;

    private final AuthenticatedUser responsibleA =
            new AuthenticatedUser(10L, "11111111", "resp.a@mail.com", true, List.of(Roles.RESPONSIBLE), COMPANY_A);
    private final AuthenticatedUser responsibleAndDriverA = new AuthenticatedUser(
            11L, "11111112", "resp.chofer.a@mail.com", true, List.of(Roles.RESPONSIBLE, Roles.DRIVER), COMPANY_A);
    private final AuthenticatedUser driverA =
            new AuthenticatedUser(12L, "11111113", "chofer.a@mail.com", true, List.of(Roles.DRIVER), COMPANY_A);

    // "Base de datos" en memoria
    private Map<Long, Vehicle> vehicles;
    private Map<Long, AppUser> users;
    private Map<Long, Long> companyOfUser;
    private Map<Long, Trip> trips;
    private Map<Long, Company> companies;
    private List<Object> persisted;

    private TripBean tripBean;

    @BeforeEach
    void setUp() throws Exception {
        vehicles = new LinkedHashMap<>();
        users = new LinkedHashMap<>();
        companyOfUser = new HashMap<>();
        trips = new LinkedHashMap<>();
        companies = new HashMap<>();
        persisted = new ArrayList<>();

        vehicles.put(100L, vehicle(100L, "AAA 1000", COMPANY_A));
        vehicles.put(200L, vehicle(200L, "BBB 2000", COMPANY_B));
        users.put(101L, driver(101L, "chofer1@a.com"));
        users.put(201L, driver(201L, "chofer1@b.com"));
        companyOfUser.put(responsibleA.getId(), COMPANY_A);
        companyOfUser.put(101L, COMPANY_A);
        companyOfUser.put(201L, COMPANY_B);
        trips.put(1000L, trip(1000L, vehicles.get(100L), 101L));
        trips.put(2000L, trip(2000L, vehicles.get(200L), 201L));

        tripBean = new TripBean();
        set(tripBean, "entityManager", inMemoryEntityManager());
    }

    // ------------------------------------------------------------------
    // Empresa A contra empresa B
    // ------------------------------------------------------------------

    @Test
    @DisplayName("El listado de viajes de un responsable solo trae los de su empresa")
    void listsOnlyOwnCompanyTrips() {
        List<TripDto> result = tripBean.list(responsibleA);

        assertEquals(List.of(1000L), result.stream().map(TripDto::getId).toList());
    }

    @Test
    @DisplayName("No se puede crear un viaje con un vehiculo de otra empresa (400, como si no existiera)")
    void cannotCreateTripWithOtherCompanyVehicle() {
        ServiceException e = assertThrows(ServiceException.class,
                () -> tripBean.create(responsibleA, newTrip(200L, 101L)));

        assertEquals(ServiceException.Type.VALIDATION, e.getType());
        assertTrue(persisted.isEmpty(), "No se debe guardar nada");
    }

    @Test
    @DisplayName("No se puede asignar un viaje a un chofer de otra empresa (400, como si no existiera)")
    void cannotAssignDriverOfOtherCompany() {
        ServiceException e = assertThrows(ServiceException.class,
                () -> tripBean.create(responsibleA, newTrip(100L, 201L)));

        assertEquals(ServiceException.Type.VALIDATION, e.getType());
        assertTrue(persisted.isEmpty(), "No se debe guardar nada");
    }

    @Test
    @DisplayName("Una empresa dada de baja no registra viajes nuevos (CU-20 2.C)")
    void inactiveCompanyCannotCreateTrips() {
        Company inactive = new Company();
        inactive.setActive(false);
        companies.put(COMPANY_A, inactive);

        ServiceException e = assertThrows(ServiceException.class,
                () -> tripBean.create(responsibleA, newTrip(100L, 101L)));

        assertEquals("COMPANY_INACTIVE", e.getCode());
        assertTrue(persisted.isEmpty(), "No se debe guardar nada");
    }

    @Test
    @DisplayName("Un responsable no ve los eventos de un viaje de otra empresa")
    void cannotReadEventsOfOtherCompanyTrip() {
        assertThrows(AccessDeniedException.class,
                () -> tripBean.getTripEventsForCompanyResponsible(responsibleA.getId(), 2000L));
    }

    @Test
    @DisplayName("Un responsable si ve los eventos de un viaje de su empresa")
    void readsEventsOfOwnCompanyTrip() {
        assertEquals(List.of(), tripBean.getTripEventsForCompanyResponsible(responsibleA.getId(), 1000L));
    }

    @Test
    @DisplayName("Un usuario con dos roles sigue limitado a su empresa al actuar como responsable")
    void twoRolesKeepCompanyRules() {
        assertEquals(List.of(1000L), tripBean.list(responsibleAndDriverA).stream().map(TripDto::getId).toList());
        assertThrows(ServiceException.class, () -> tripBean.create(responsibleAndDriverA, newTrip(200L, 101L)));
    }

    @Test
    @DisplayName("Un chofer no usa el servicio de viajes de la empresa (403)")
    void driverCannotUseCompanyTripService() {
        assertThrows(AccessDeniedException.class, () -> tripBean.list(driverA));
        assertThrows(AccessDeniedException.class, () -> tripBean.create(driverA, newTrip(100L, 101L)));
    }

    @Test
    @DisplayName("Un responsable sin empresa no usa el servicio de viajes (403)")
    void responsibleWithoutCompanyIsRejected() {
        AuthenticatedUser noCompany =
                new AuthenticatedUser(13L, "11111114", "sin.empresa@mail.com", true, List.of(Roles.RESPONSIBLE), null);

        assertThrows(AccessDeniedException.class, () -> tripBean.list(noCompany));
    }

    // ------------------------------------------------------------------
    // Signup
    // ------------------------------------------------------------------

    @Test
    @DisplayName("El signup crea la cuenta sin roles ni empresa (solo inserta el usuario)")
    void signupCreatesUserWithoutRoles() throws Exception {
        AuthenticationBean auth = new AuthenticationBean();
        set(auth, "entityManager", inMemoryEntityManager());
        set(auth, "passwordService", new PasswordService() {
            @Override
            public String hashPassword(String plainPassword) {
                return "hash";
            }
        });

        AuthenticatedUser created = auth.signup("45678901", "nuevo@mail.com", "secreta123");

        assertTrue(created.getRoles().isEmpty(), "Roles: " + created.getRoles());
        assertEquals(null, created.getCompanyId());
        assertEquals(1, persisted.size());
        assertTrue(persisted.get(0) instanceof AppUser);
    }

    // ------------------------------------------------------------------
    // Datos
    // ------------------------------------------------------------------

    private static TripCreateDto newTrip(Long vehicleId, Long driverId) {
        TripCreateDto dto = new TripCreateDto();
        dto.setOrigin("Montevideo");
        dto.setDestination("Durazno");
        dto.setClientIndustry("Forestal");
        dto.setCargoVolume(new BigDecimal("10"));
        dto.setGuideAt(LocalDate.now(ZONE).plusDays(1).atTime(8, 0).toString());
        dto.setVehicleId(vehicleId);
        dto.setDriverId(driverId);
        return dto;
    }

    private static Vehicle vehicle(Long id, String plate, Long companyId) {
        OffsetDateTime now = OffsetDateTime.now(ZONE);
        Vehicle v = new Vehicle();
        v.setId(id);
        v.setLicensePlate(plate);
        v.setCompanyId(companyId);
        v.setLoadCapacity(new BigDecimal("30"));
        v.setItvExpirationAt(now.plusYears(1));
        v.setPermitStartAt(now.minusYears(1));
        v.setPermitExpirationAt(now.plusYears(1));
        return v;
    }

    private static AppUser driver(Long id, String email) throws Exception {
        AppUser u = new AppUser();
        set(u, "id", id);
        u.setEmail(email);
        u.setActive(true);
        return u;
    }

    private static Trip trip(Long id, Vehicle vehicle, Long driverId) {
        Guide guide = new Guide();
        guide.setOrigin("Origen " + id);
        guide.setDestination("Destino " + id);
        guide.setClientIndustry("Rubro");
        guide.setCargoVolume(new BigDecimal("10"));
        guide.setGuideAt(OffsetDateTime.now(ZONE));
        Trip t = new Trip();
        t.setId(id);
        t.setGuide(guide);
        t.setVehicle(vehicle);
        t.setDriverUserId(driverId);
        return t;
    }

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    // ------------------------------------------------------------------
    // EntityManager falso (en memoria)
    // ------------------------------------------------------------------

    private EntityManager inMemoryEntityManager() {
        return (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[] { EntityManager.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "find" -> {
                        Class<?> type = (Class<?>) args[0];
                        if (type == Vehicle.class) yield vehicles.get(args[1]);
                        if (type == AppUser.class) yield users.get(args[1]);
                        if (type == Trip.class) yield trips.get(args[1]);
                        if (type == Company.class) yield companies.get(args[1]);
                        yield null;
                    }
                    case "persist" -> {
                        persisted.add(args[0]);
                        yield null;
                    }
                    case "flush" -> null;
                    case "createQuery" -> query((String) args[0]);
                    case "createNativeQuery" -> query((String) args[0]);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    @SuppressWarnings("unchecked")
    private TypedQuery<Object> query(String ql) {
        Map<Object, Object> params = new HashMap<>();
        return (TypedQuery<Object>) Proxy.newProxyInstance(
                TypedQuery.class.getClassLoader(),
                new Class<?>[] { TypedQuery.class, Query.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "setParameter" -> {
                        params.put(args[0], args[1]);
                        yield proxy;
                    }
                    case "setMaxResults" -> proxy;
                    case "getResultList" -> results(ql, params);
                    case "getResultStream" -> results(ql, params).stream();
                    case "getSingleResult" -> results(ql, params).get(0);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    /** Simula las consultas que hacen TripBean y AuthenticationBean en estos casos. */
    private List<Object> results(String ql, Map<Object, Object> params) {
        if (ql.contains("t.vehicle.companyId = :companyId")) {       // listado de viajes por empresa
            return trips.values().stream()
                    .filter(t -> t.getVehicle().getCompanyId().equals(params.get("companyId")))
                    .map(t -> (Object) t)
                    .toList();
        }
        if (ql.contains("company_membership m where m.user_id")) {  // empresa de un usuario
            Long company = companyOfUser.get(params.get(1));
            return company == null ? List.of() : List.of(company);
        }
        if (ql.contains("count(u) from AppUser")) {                  // signup: email o cédula ya usados
            return List.of(0L);
        }
        if (ql.contains("count(*)")) {                               // ¿tiene el rol?
            return List.of(1L);
        }
        return List.of();                                            // eventos, roles, nombres: vacíos
    }
}
