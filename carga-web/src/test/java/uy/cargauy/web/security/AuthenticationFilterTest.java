package uy.cargauy.web.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.security.Principal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import uy.cargauy.common.AuthService;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;

/**
 * B8: tests propios de AuthenticationFilter, sin WildFly.
 * Usa Resources de mentira (al final del archivo) para probar cada combinación de anotaciones,
 * sin depender de los Resources reales (esos los cubren AuthorizationTests y AdminUserResourceTest).
 * La "base" es el mapa database, que el filtro consulta con AuthService.findById (U3).
 */
class AuthenticationFilterTest {

    private static final String SECRET = "clave-de-prueba-para-tests-con-mas-de-32-caracteres";
    private static final String OTHER_SECRET = "otra-clave-distinta-para-tests-tambien-larga-123";

    private TokenService tokenService;

    /** Usuarios tal como están en la base. */
    private final Map<Long, AuthenticatedUser> database = new HashMap<>();
    private int databaseLookups;

    private final AuthenticatedUser driver = user(1L, true, List.of(Roles.DRIVER));
    private final AuthenticatedUser noRoles = user(2L, true, List.of());
    private final AuthenticatedUser responsibleAndDriver = user(3L, true, List.of(Roles.RESPONSIBLE, Roles.DRIVER));
    private final AuthenticatedUser responsible = user(4L, true, List.of(Roles.RESPONSIBLE));

    // Lo que el filtro hizo con el último pedido
    private Response aborted;
    private SecurityContext installedContext;

    @BeforeEach
    void setUp() {
        tokenService = new TokenService(SECRET, Duration.ofHours(12));
        database.clear();
        for (AuthenticatedUser u : List.of(driver, noRoles, responsibleAndDriver, responsible)) {
            database.put(u.getId(), u);
        }
        databaseLookups = 0;
    }

    // ------------------------------------------------------------------
    // Rutas públicas
    // ------------------------------------------------------------------

    @Test
    @DisplayName("OPTIONS (preflight de CORS) pasa sin token, aunque el endpoint pida un rol")
    void optionsPassesWithoutToken() {
        assertNull(run("OPTIONS", null, FakeResource.class, "driverEndpoint"));
    }

    @Test
    @DisplayName("Si el pedido no corresponde a ningún método (ruta inexistente), el filtro no interviene")
    void noResourceMethodPasses() {
        assertNull(run("GET", null, FakeResource.class, null));
    }

    @Test
    @DisplayName("@PermitAll en el método: pasa sin token")
    void permitAllOnMethod() {
        assertNull(run("GET", null, FakeResource.class, "publicEndpoint"));
    }

    @Test
    @DisplayName("@PermitAll en la clase: sus métodos pasan sin token")
    void permitAllOnClass() {
        assertNull(run("GET", null, PublicResource.class, "anything"));
    }

    @Test
    @DisplayName("@RolesAllowed en un método de una clase @PermitAll: ese método sí pide token y rol")
    void rolesAllowedInsidePublicClass() {
        assertEquals("MISSING_TOKEN", errorOf(run("GET", null, PublicResource.class, "driverOnly")));
        assertNull(run("GET", bearer(driver), PublicResource.class, "driverOnly"));
        assertEquals(403, statusOf(run("GET", bearer(responsible), PublicResource.class, "driverOnly")));
    }

    @Test
    @DisplayName("@PermitAll en un método de una clase @RolesAllowed: ese método es público")
    void permitAllInsideProtectedClass() {
        assertNull(run("GET", null, ResponsibleResource.class, "open"));
    }

    @Test
    @DisplayName("Un endpoint público no consulta la base ni deja un SecurityContext")
    void publicEndpointDoesNotTouchTheDatabase() {
        run("GET", bearer(driver), FakeResource.class, "publicEndpoint");

        assertEquals(0, databaseLookups);
        assertNull(installedContext);
    }

    // ------------------------------------------------------------------
    // Token ausente o inválido
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Sin header Authorization -> 401 MISSING_TOKEN, en JSON con authenticated=false")
    void missingHeader() {
        Response response = run("GET", null, FakeResource.class, "authenticatedEndpoint");

        assertEquals(401, statusOf(response));
        assertEquals(MediaType.APPLICATION_JSON_TYPE, response.getMediaType());
        Map<?, ?> body = (Map<?, ?>) response.getEntity();
        assertEquals(false, body.get("authenticated"));
        assertEquals("MISSING_TOKEN", body.get("error"));
        assertNotNull(body.get("message"));
    }

    @Test
    @DisplayName("Header que no es Bearer (por ejemplo, Basic) -> 401 MISSING_TOKEN")
    void nonBearerHeader() {
        assertEquals("MISSING_TOKEN", errorOf(run("GET", "Basic dXNlcjpwYXNz", FakeResource.class, "authenticatedEndpoint")));
    }

    @Test
    @DisplayName("'Bearer' sin token, o con solo espacios -> 401 MISSING_TOKEN")
    void bearerWithoutToken() {
        assertEquals("MISSING_TOKEN", errorOf(run("GET", "Bearer", FakeResource.class, "authenticatedEndpoint")));
        assertEquals("MISSING_TOKEN", errorOf(run("GET", "Bearer ", FakeResource.class, "authenticatedEndpoint")));
        assertEquals("MISSING_TOKEN", errorOf(run("GET", "Bearer    ", FakeResource.class, "authenticatedEndpoint")));
    }

    @Test
    @DisplayName("El prefijo Bearer no distingue mayúsculas ('bearer <token>' también sirve)")
    void bearerPrefixIsCaseInsensitive() {
        String token = tokenService.createToken(driver);

        assertNull(run("GET", "bearer " + token, FakeResource.class, "authenticatedEndpoint"));
        assertNull(run("GET", "BEARER " + token, FakeResource.class, "authenticatedEndpoint"));
    }

    @Test
    @DisplayName("Token adulterado, firmado con otra clave o que no es un JWT -> 401 INVALID_TOKEN")
    void invalidToken() {
        String token = tokenService.createToken(driver);
        String tampered = token.substring(0, token.length() - 2) + (token.endsWith("A") ? "BB" : "AA");
        String otherKey = new TokenService(OTHER_SECRET, Duration.ofHours(1)).createToken(driver);

        assertEquals("INVALID_TOKEN", errorOf(run("GET", "Bearer " + tampered, FakeResource.class, "authenticatedEndpoint")));
        assertEquals("INVALID_TOKEN", errorOf(run("GET", "Bearer " + otherKey, FakeResource.class, "authenticatedEndpoint")));
        assertEquals("INVALID_TOKEN", errorOf(run("GET", "Bearer no-es-un-jwt", FakeResource.class, "authenticatedEndpoint")));
        assertEquals(0, databaseLookups);
    }

    @Test
    @DisplayName("Token vencido -> 401 INVALID_TOKEN")
    void expiredToken() {
        String expired = new TokenService(SECRET, Duration.ofMinutes(-5)).createToken(driver);

        Response response = run("GET", "Bearer " + expired, FakeResource.class, "authenticatedEndpoint");

        assertEquals(401, statusOf(response));
        assertEquals("INVALID_TOKEN", errorOf(response));
    }

    @Test
    @DisplayName("Token válido de un usuario que ya no existe en la base -> 401 INVALID_TOKEN")
    void userNoLongerExists() {
        String token = bearer(driver);
        database.remove(driver.getId());

        assertEquals("INVALID_TOKEN", errorOf(run("GET", token, FakeResource.class, "authenticatedEndpoint")));
    }

    @Test
    @DisplayName("Cuenta desactivada -> 401 ACCOUNT_DISABLED aunque el token sea válido, y no deja SecurityContext")
    void disabledAccount() {
        String token = bearer(driver);
        database.put(driver.getId(), user(driver.getId(), false, List.of(Roles.DRIVER)));

        Response response = run("GET", token, FakeResource.class, "driverEndpoint");

        assertEquals(401, statusOf(response));
        assertEquals("ACCOUNT_DISABLED", errorOf(response));
        assertNull(installedContext);
    }

    // ------------------------------------------------------------------
    // Roles
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Endpoint sin @RolesAllowed: entra cualquier usuario autenticado, incluso sin roles")
    void authenticatedOnly() {
        assertNull(run("GET", bearer(noRoles), FakeResource.class, "authenticatedEndpoint"));
        assertNull(run("GET", bearer(driver), FakeResource.class, "authenticatedEndpoint"));
    }

    @Test
    @DisplayName("Rol que no corresponde -> 403 FORBIDDEN")
    void wrongRole() {
        Response response = run("GET", bearer(responsible), FakeResource.class, "driverEndpoint");

        assertEquals(403, statusOf(response));
        assertEquals("FORBIDDEN", errorOf(response));
        assertEquals(403, statusOf(run("GET", bearer(noRoles), FakeResource.class, "driverEndpoint")));
    }

    @Test
    @DisplayName("Con varios roles permitidos, alcanza con tener uno")
    void anyOfTheAllowedRoles() {
        assertNull(run("GET", bearer(responsibleAndDriver), FakeResource.class, "responsibleOrOfficialEndpoint"));
        assertNull(run("GET", bearer(responsible), FakeResource.class, "responsibleOrOfficialEndpoint"));
        assertEquals(403, statusOf(run("GET", bearer(driver), FakeResource.class, "responsibleOrOfficialEndpoint")));
    }

    @Test
    @DisplayName("@RolesAllowed del método reemplaza al de la clase")
    void methodRolesOverrideClassRoles() {
        // Hereda RESPONSIBLE de la clase
        assertNull(run("GET", bearer(responsible), ResponsibleResource.class, "inherited"));
        assertEquals(403, statusOf(run("GET", bearer(driver), ResponsibleResource.class, "inherited")));
        // El método pide DRIVER: el RESPONSIBLE de la clase ya no alcanza
        assertNull(run("GET", bearer(driver), ResponsibleResource.class, "overridden"));
        assertEquals(403, statusOf(run("GET", bearer(responsible), ResponsibleResource.class, "overridden")));
    }

    @Test
    @DisplayName("Mandan los roles de la base, no los del token (U3)")
    void rolesComeFromTheDatabase() {
        // El token dice RESPONSIBLE, pero en la base es DRIVER: no entra
        String staleToken = "Bearer " + tokenService.createToken(user(driver.getId(), true, List.of(Roles.RESPONSIBLE)));
        assertEquals(403, statusOf(run("GET", staleToken, ResponsibleResource.class, "inherited")));

        // El token dice DRIVER, pero en la base ya es RESPONSIBLE: entra sin volver a loguearse
        String oldToken = bearer(driver);
        database.put(driver.getId(), user(driver.getId(), true, List.of(Roles.RESPONSIBLE)));
        assertNull(run("GET", oldToken, ResponsibleResource.class, "inherited"));
    }

    // ------------------------------------------------------------------
    // SecurityContext
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Deja en el SecurityContext al usuario de la base y conserva si el pedido llegó por HTTPS")
    void installsSecurityContextWithDatabaseUser() {
        String token = bearer(driver);
        database.put(driver.getId(), user(driver.getId(), true, List.of(Roles.DRIVER, Roles.AUTHORITY)));

        assertNull(run("GET", token, FakeResource.class, "authenticatedEndpoint", Boolean.TRUE));

        assertNotNull(installedContext);
        AuthenticatedUser installed = ((AuthenticatedPrincipal) installedContext.getUserPrincipal()).getUser();
        assertEquals(driver.getId(), installed.getId());
        assertEquals(List.of(Roles.DRIVER, Roles.AUTHORITY), installed.getRoles());
        assertTrue(installedContext.isUserInRole(Roles.AUTHORITY));
        assertFalse(installedContext.isUserInRole(Roles.ADMINISTRATOR));
        assertEquals("Bearer", installedContext.getAuthenticationScheme());
        assertTrue(installedContext.isSecure());
        assertEquals(1, databaseLookups);
    }

    @Test
    @DisplayName("Si el pedido no traía SecurityContext, isSecure queda en false")
    void insecureWhenNoOriginalContext() {
        assertNull(run("GET", bearer(driver), FakeResource.class, "authenticatedEndpoint", null));

        assertFalse(installedContext.isSecure());
    }

    // ------------------------------------------------------------------
    // Resources de mentira: cada uno con una combinación de anotaciones
    // ------------------------------------------------------------------

    /** Sin anotaciones de clase: cada método define lo suyo. */
    static class FakeResource {
        @PermitAll
        public void publicEndpoint() { }

        /** Sin anotación: exige token válido, cualquier rol. */
        public void authenticatedEndpoint() { }

        @RolesAllowed(Roles.DRIVER)
        public void driverEndpoint() { }

        @RolesAllowed({ Roles.RESPONSIBLE, Roles.OFFICIAL })
        public void responsibleOrOfficialEndpoint() { }
    }

    @PermitAll
    static class PublicResource {
        public void anything() { }

        @RolesAllowed(Roles.DRIVER)
        public void driverOnly() { }
    }

    @RolesAllowed(Roles.RESPONSIBLE)
    static class ResponsibleResource {
        public void inherited() { }

        @RolesAllowed(Roles.DRIVER)
        public void overridden() { }

        @PermitAll
        public void open() { }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static AuthenticatedUser user(Long id, boolean active, List<String> roles) {
        return new AuthenticatedUser(id, "1234567" + id, "user" + id + "@mail.com", active, roles, null);
    }

    private String bearer(AuthenticatedUser u) {
        return "Bearer " + tokenService.createToken(u);
    }

    private static int statusOf(Response response) {
        return response == null ? 200 : response.getStatus();
    }

    private static Object errorOf(Response response) {
        return response == null ? null : ((Map<?, ?>) response.getEntity()).get("error");
    }

    /** Pasa un pedido por el filtro (sin HTTPS). Devuelve la respuesta con la que lo cortó, o null si lo dejó pasar. */
    private Response run(String httpMethod, String authorization, Class<?> resource, String methodName) {
        return run(httpMethod, authorization, resource, methodName, Boolean.FALSE);
    }

    /** secure: TRUE = llegó por HTTPS, FALSE = por HTTP, null = el pedido no traía SecurityContext. */
    private Response run(String httpMethod, String authorization, Class<?> resource, String methodName, Boolean secure) {
        AuthenticationFilter filter = new AuthenticationFilter();
        filter.tokenService = tokenService;
        filter.authService = authService();
        filter.resourceInfo = resourceInfo(resource, methodName == null ? null : method(resource, methodName));

        aborted = null;
        installedContext = null;
        filter.filter(request(httpMethod, authorization, secure));
        return aborted;
    }

    private AuthService authService() {
        return new AuthService() {
            @Override
            public AuthenticatedUser findById(Long userId) {
                databaseLookups++;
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

    private ContainerRequestContext request(String httpMethod, String authorization, Boolean secure) {
        SecurityContext original = secure == null ? null : new SecurityContext() {
            @Override public Principal getUserPrincipal() { return null; }
            @Override public boolean isUserInRole(String role) { return false; }
            @Override public boolean isSecure() { return secure; }
            @Override public String getAuthenticationScheme() { return null; }
        };
        return (ContainerRequestContext) Proxy.newProxyInstance(
                ContainerRequestContext.class.getClassLoader(),
                new Class<?>[] { ContainerRequestContext.class },
                (proxy, m, args) -> switch (m.getName()) {
                    case "getMethod" -> httpMethod;
                    case "getHeaderString" -> HttpHeaders.AUTHORIZATION.equals(args[0]) ? authorization : null;
                    case "getSecurityContext" -> original;
                    case "setSecurityContext" -> {
                        installedContext = (SecurityContext) args[0];
                        yield null;
                    }
                    case "abortWith" -> {
                        aborted = (Response) args[0];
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
        try {
            return resource.getDeclaredMethod(name);
        } catch (NoSuchMethodException exception) {
            throw new AssertionError(resource.getSimpleName() + " no tiene el método " + name, exception);
        }
    }
}