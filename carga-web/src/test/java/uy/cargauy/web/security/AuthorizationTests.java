package uy.cargauy.web.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import uy.cargauy.common.AuthService;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;
import uy.cargauy.web.AuthResource;
import uy.cargauy.web.CompanyApplicationResource;
import uy.cargauy.web.DriverResource;
import uy.cargauy.web.HealthResource;
import uy.cargauy.web.MonitoringResource;
import uy.cargauy.web.PublicInformationResource;
import uy.cargauy.web.TripResource;
import uy.cargauy.web.VehicleResource;

/**
 * Q1: casos mínimos de autorización del documento de roles (sección 9), a nivel del filtro
 * de seguridad y de los Resources. Cada pedido pasa por {@link AuthenticationFilter} igual que
 * en WildFly: token, usuario actual en la base (U3), rol pedido por el endpoint y respuesta 401/403.
 * La "base" es el mapa {@link #database}, que el filtro consulta a través de {@link AuthService#findById}.
 */
class AuthorizationTests {

    private static final String SECRET = "clave-de-prueba-para-tests-con-mas-de-32-caracteres";
    private static final Long COMPANY_A = 1L;

    private static final List<Class<?>> RESOURCES = List.of(
            AuthResource.class, CompanyApplicationResource.class, DriverResource.class, HealthResource.class,
            TripResource.class, VehicleResource.class, PublicInformationResource.class, MonitoringResource.class);

    private TokenService tokenService;

    @Test
    @DisplayName("CU-22 exige OFFICIAL: responsable recibe 403 y sin token recibe 401")
    void monitoringIsOnlyForOfficials() {
        for (String endpoint : List.of("list", "detail")) {
            assertEquals(401, statusWithHeader(null, MonitoringResource.class, endpoint));
            for (AuthenticatedUser user : List.of(responsible, driver, newUser, responsibleAndDriver)) {
                assertEquals(403, status(user, MonitoringResource.class, endpoint));
            }
            assertEquals(200, status(official, MonitoringResource.class, endpoint));
        }
    }

    /** Usuarios tal como están en la base; el filtro los lee en cada pedido (U3). */
    private final Map<Long, AuthenticatedUser> database = new HashMap<>();

    private final AuthenticatedUser newUser = user(1L, List.of(), null);
    private final AuthenticatedUser driver = user(2L, List.of(Roles.DRIVER), COMPANY_A);
    private final AuthenticatedUser responsible = user(3L, List.of(Roles.RESPONSIBLE), COMPANY_A);
    private final AuthenticatedUser responsibleAndDriver = user(4L, List.of(Roles.RESPONSIBLE, Roles.DRIVER), COMPANY_A);
    private final AuthenticatedUser official = user(5L, List.of(Roles.OFFICIAL), null);

    @BeforeEach
    void setUp() {
        tokenService = new TokenService(SECRET, Duration.ofHours(12));
        database.clear();
        for (AuthenticatedUser u : List.of(newUser, driver, responsible, responsibleAndDriver, official)) {
            database.put(u.getId(), u);
        }
    }

    // ------------------------------------------------------------------
    // Usuario recién registrado (sin roles)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Un usuario recien registrado (sin roles) no entra a endpoints de chofer ni de empresa (403)")
    void newUserHasNoPrivilegedAccess() {
        assertEquals(403, status(newUser, DriverResource.class, "getAssignedTrip"));
        assertEquals(403, status(newUser, DriverResource.class, "registerEvent"));
        assertEquals(403, status(newUser, VehicleResource.class, "list"));
        assertEquals(403, status(newUser, VehicleResource.class, "create"));
        assertEquals(403, status(newUser, TripResource.class, "list"));
        assertEquals(403, status(newUser, TripResource.class, "create"));
    }

    @Test
    @DisplayName("Un usuario sin roles puede consultar quien es (GET /auth/me)")
    void newUserCanReadItself() {
        assertEquals(200, status(newUser, AuthResource.class, "me"));
    }

    @Test
    @DisplayName("Un token con roles inventados (firmado con otra clave) se rechaza (401)")
    void forgedRolesAreRejected() {
        TokenService attacker = new TokenService("clave-del-atacante-tambien-de-mas-de-32-caracteres", Duration.ofHours(1));
        String forged = attacker.createToken(user(1L, List.of(Roles.ADMINISTRATOR, Roles.RESPONSIBLE), COMPANY_A));

        assertEquals(401, statusWithHeader("Bearer " + forged, VehicleResource.class, "list"));
    }

    @Test
    @DisplayName("Sin token o con token mal formado: 401, aunque el endpoint sea de cualquier rol")
    void missingOrInvalidTokenIs401() {
        assertEquals(401, statusWithHeader(null, AuthResource.class, "me"));
        assertEquals(401, statusWithHeader("Bearer ", DriverResource.class, "getAssignedTrip"));
        assertEquals(401, statusWithHeader("Bearer no-es-un-jwt", VehicleResource.class, "list"));
    }

    // ------------------------------------------------------------------
    // Revocación con el token vigente (U3)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Si se desactiva la cuenta, el token que ya tenia deja de servir (401 ACCOUNT_DISABLED)")
    void disabledAccountIsRejectedWithValidToken() {
        String token = "Bearer " + tokenService.createToken(driver);
        database.put(driver.getId(), new AuthenticatedUser(driver.getId(), driver.getNationalId(), driver.getEmail(),
                false, driver.getRoles(), driver.getCompanyId()));

        Response response = abortedWith(token, DriverResource.class, "getAssignedTrip");

        assertEquals(401, response.getStatus());
        assertEquals("ACCOUNT_DISABLED", ((Map<?, ?>) response.getEntity()).get("error"));
        assertEquals(401, statusWithHeader(token, AuthResource.class, "me"));
    }

    @Test
    @DisplayName("Si se le quita el rol de chofer, el token que ya tenia no entra a endpoints de chofer (403)")
    void removedRoleIsRejectedWithValidToken() {
        String token = "Bearer " + tokenService.createToken(driver);
        database.put(driver.getId(), user(driver.getId(), List.of(), driver.getCompanyId()));

        assertEquals(403, statusWithHeader(token, DriverResource.class, "getAssignedTrip"));
        assertEquals(403, statusWithHeader(token, DriverResource.class, "registerEvent"));
        // Sigue pudiendo consultar quien es, para que la app muestre "ya no tenes acceso como chofer".
        assertEquals(200, statusWithHeader(token, AuthResource.class, "me"));
    }

    @Test
    @DisplayName("Un rol dado despues del login se respeta sin volver a iniciar sesion")
    void grantedRoleAppliesWithExistingToken() {
        String token = "Bearer " + tokenService.createToken(newUser);
        database.put(newUser.getId(), user(newUser.getId(), List.of(Roles.RESPONSIBLE), COMPANY_A));

        assertEquals(200, statusWithHeader(token, VehicleResource.class, "list"));
    }

    @Test
    @DisplayName("Un token de un usuario que ya no existe se rechaza (401)")
    void deletedUserIsRejected() {
        String token = "Bearer " + tokenService.createToken(driver);
        database.remove(driver.getId());

        assertEquals(401, statusWithHeader(token, AuthResource.class, "me"));
    }

    // ------------------------------------------------------------------
    // Cada rol en lo suyo
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Un chofer usa los endpoints de chofer, pero no los de la empresa (403)")
    void driverOnlyUsesDriverEndpoints() {
        assertEquals(200, status(driver, DriverResource.class, "getAssignedTrip"));
        assertEquals(200, status(driver, DriverResource.class, "registerEvent"));
        assertEquals(403, status(driver, VehicleResource.class, "list"));
        assertEquals(403, status(driver, VehicleResource.class, "delete"));
        assertEquals(403, status(driver, TripResource.class, "create"));
    }

    @Test
    @DisplayName("Un responsable usa los endpoints de su empresa, pero no los de chofer (403)")
    void responsibleOnlyUsesCompanyEndpoints() {
        assertEquals(200, status(responsible, VehicleResource.class, "list"));
        assertEquals(200, status(responsible, TripResource.class, "create"));
        assertEquals(403, status(responsible, DriverResource.class, "getAssignedTrip"));
        assertEquals(403, status(responsible, DriverResource.class, "registerEvent"));
    }

    @Test
    @DisplayName("Un usuario con dos roles (responsable y chofer) usa los endpoints de los dos")
    void userWithTwoRolesUsesBoth() {
        assertEquals(200, status(responsibleAndDriver, VehicleResource.class, "list"));
        assertEquals(200, status(responsibleAndDriver, TripResource.class, "create"));
        assertEquals(200, status(responsibleAndDriver, DriverResource.class, "getAssignedTrip"));
        assertEquals(200, status(responsibleAndDriver, DriverResource.class, "registerEvent"));
    }

    // ------------------------------------------------------------------
    // Endpoints del funcionario
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Responsable, chofer o usuario sin roles no listan ni resuelven solicitudes de empresa (403)")
    void onlyOfficialReviewsCompanyApplications() {
        for (AuthenticatedUser user : List.of(newUser, driver, responsible, responsibleAndDriver)) {
            assertEquals(403, status(user, CompanyApplicationResource.class, "listApplications"), "listar como " + user.getRoles());
            assertEquals(403, status(user, CompanyApplicationResource.class, "reviewApplication"), "resolver como " + user.getRoles());
        }
        assertEquals(200, status(official, CompanyApplicationResource.class, "listApplications"));
        assertEquals(200, status(official, CompanyApplicationResource.class, "reviewApplication"));
    }

    @Test
    @DisplayName("Solo un funcionario da de alta, modifica, da de baja y ve la fiscalización de empresas (CU-20)")
    void onlyOfficialManagesCompanies() {
        List<String> endpoints = List.of("listCompanies", "createCompany", "updateCompany",
                "deactivateCompany", "listCompanyInspectionCases");
        for (String endpoint : endpoints) {
            for (AuthenticatedUser user : List.of(newUser, driver, responsible, responsibleAndDriver)) {
                assertEquals(403, status(user, CompanyApplicationResource.class, endpoint), endpoint + " como " + user.getRoles());
            }
            assertEquals(200, status(official, CompanyApplicationResource.class, endpoint), endpoint);
        }
    }

    @Test
    @DisplayName("Cualquier usuario autenticado puede enviar una solicitud de empresa")
    void anyAuthenticatedUserCanApply() {
        assertEquals(200, status(newUser, CompanyApplicationResource.class, "createApplication"));
        assertEquals(401, statusWithHeader(null, CompanyApplicationResource.class, "createApplication"));
    }

    @Test
    @DisplayName("Un funcionario no gestiona choferes de una empresa (403); un responsable si")
    void officialCannotManageCompanyDrivers() {
        assertEquals(403, status(official, CompanyApplicationResource.class, "linkDriver"));
        assertEquals(403, status(official, CompanyApplicationResource.class, "unlinkDriver"));
        assertEquals(403, status(driver, CompanyApplicationResource.class, "linkDriver"));
        assertEquals(200, status(responsible, CompanyApplicationResource.class, "linkDriver"));
        assertEquals(200, status(responsible, CompanyApplicationResource.class, "unlinkDriver"));
    }

    // ------------------------------------------------------------------
    // Mapa de endpoints
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Endpoints de chofer: solo DRIVER. Endpoints de empresa: solo RESPONSIBLE")
    void rolesPerResource() {
        for (Method m : endpoints(DriverResource.class)) {
            assertEquals(Set.of(Roles.DRIVER), allowedRoles(m), m.getName());
        }
        for (Class<?> companyResource : List.of(VehicleResource.class, TripResource.class)) {
            for (Method m : endpoints(companyResource)) {
                assertEquals(Set.of(Roles.RESPONSIBLE), allowedRoles(m), companyResource.getSimpleName() + "." + m.getName());
            }
        }
    }

    @Test
    @DisplayName("Solo acceso, salud e información pública se pueden usar sin token")
    void onlyExplicitPublicEndpointsArePublic() {
        Set<String> publicEndpoints = new TreeSet<>();
        for (Class<?> resource : RESOURCES) {
            for (Method m : endpoints(resource)) {
                if (isPublic(m)) {
                    publicEndpoints.add(resource.getSimpleName() + "." + m.getName());
                }
            }
        }
        assertEquals(Set.of(
            "AuthResource.login", 
            "AuthResource.signup", 
            "AuthResource.gubuyLogin", 
            "AuthResource.gubuyCallback", 
            "AuthResource.gubuyExchange", 
            "HealthResource.health",
            "PublicInformationResource.permits",
            "PublicInformationResource.statistics"
        ), publicEndpoints);
    }

    @Test
    @DisplayName("CU-24 y CU-25 funcionan sin token e incluso con una sesión vencida")
    void publicInformationNeedsNoSession() {
        for (String endpoint : List.of("permits", "statistics")) {
            assertEquals(200, statusWithHeader(null, PublicInformationResource.class, endpoint));
            assertEquals(200, statusWithHeader("Bearer expired", PublicInformationResource.class, endpoint));
        }
    }

    @Test
    @DisplayName("El signup no recibe roles ni empresa: no hay forma de pedirlos al registrarse")
    void signupRequestHasNoRoles() {
        List<String> properties = new ArrayList<>();
        for (Method m : AuthResource.SignupRequest.class.getMethods()) {
            if (m.getName().startsWith("set")) {
                properties.add(m.getName().substring(3).toLowerCase());
            }
        }
        assertTrue(properties.stream().noneMatch(p -> p.contains("role") || p.contains("company")),
                "El signup acepta: " + properties);
    }

    // ------------------------------------------------------------------
    // Helpers: pasar un pedido por el filtro
    // ------------------------------------------------------------------

    private static AuthenticatedUser user(Long id, List<String> roles, Long companyId) {
        return new AuthenticatedUser(id, "1234567" + id, "user" + id + "@mail.com", true, roles, companyId);
    }

    /** Código que devolvería el filtro: 200 si deja pasar el pedido. */
    private int status(AuthenticatedUser user, Class<?> resource, String methodName) {
        return statusWithHeader("Bearer " + tokenService.createToken(user), resource, methodName);
    }

    private int statusWithHeader(String authorization, Class<?> resource, String methodName) {
        Response response = abortedWith(authorization, resource, methodName);
        return response == null ? 200 : response.getStatus();
    }

    /** Respuesta con la que el filtro corta el pedido, o null si lo deja pasar. */
    private Response abortedWith(String authorization, Class<?> resource, String methodName) {
        AuthenticationFilter filter = new AuthenticationFilter();
        filter.tokenService = tokenService;
        filter.authService = authService();
        filter.resourceInfo = resourceInfo(resource, method(resource, methodName));

        Response[] aborted = new Response[1];
        filter.filter(request(authorization, aborted));
        return aborted[0];
    }

    private AuthService authService() {
        return new AuthService() {
            @Override
            public AuthenticatedUser findById(Long userId) {
                return database.get(userId);
            }

            @Override
            public AuthenticatedUser signup(String nationalId, String email, String plainPassword) {
                throw new UnsupportedOperationException();
            }

            @Override
            public AuthenticatedUser login(String email, String plainPassword) {
                throw new UnsupportedOperationException();
            }
        };
    }

    private static ContainerRequestContext request(String authorization, Response[] aborted) {
        return (ContainerRequestContext) Proxy.newProxyInstance(
                ContainerRequestContext.class.getClassLoader(),
                new Class<?>[] { ContainerRequestContext.class },
                (proxy, m, args) -> switch (m.getName()) {
                    case "getMethod" -> "GET";
                    case "getHeaderString" -> HttpHeaders.AUTHORIZATION.equals(args[0]) ? authorization : null;
                    case "getSecurityContext" -> null;
                    case "setSecurityContext" -> null;
                    case "abortWith" -> {
                        aborted[0] = (Response) args[0];
                        yield null;
                    }
                    default -> throw new UnsupportedOperationException(m.getName());
                });
    }

    private static ResourceInfo resourceInfo(Class<?> resource, Method method) {
        return new ResourceInfo() {
            @Override
            public Method getResourceMethod() {
                return method;
            }

            @Override
            public Class<?> getResourceClass() {
                return resource;
            }
        };
    }

    private static Method method(Class<?> resource, String name) {
        return endpoints(resource).stream()
                .filter(m -> m.getName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError(resource.getSimpleName() + " no tiene el endpoint " + name));
    }

    private static List<Method> endpoints(Class<?> resource) {
        List<Method> result = new ArrayList<>();
        for (Method m : resource.getDeclaredMethods()) {
            if (m.isAnnotationPresent(GET.class) || m.isAnnotationPresent(POST.class)
                    || m.isAnnotationPresent(PUT.class) || m.isAnnotationPresent(DELETE.class)
                    || (m.isAnnotationPresent(Path.class) && !m.isSynthetic())) {
                result.add(m);
            }
        }
        return result;
    }

    private static boolean isPublic(Method m) {
        Class<?> resource = m.getDeclaringClass();
        return m.isAnnotationPresent(PermitAll.class)
                || (!m.isAnnotationPresent(RolesAllowed.class)
                        && resource.isAnnotationPresent(PermitAll.class));
    }

    private static Set<String> allowedRoles(Method m) {
        assertFalse(isPublic(m), m.getName() + " no deberia ser publico");
        RolesAllowed roles = m.getAnnotation(RolesAllowed.class);
        if (roles == null) {
            roles = m.getDeclaringClass().getAnnotation(RolesAllowed.class);
        }
        return roles == null ? Set.of() : Set.of(roles.value());
    }
}
