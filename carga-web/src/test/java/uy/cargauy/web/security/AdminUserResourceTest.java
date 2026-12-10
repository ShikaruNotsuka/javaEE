package uy.cargauy.web.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import uy.cargauy.common.AdminUserService;
import uy.cargauy.common.AuthService;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;
import uy.cargauy.common.dto.AdminUserCreateDto;
import uy.cargauy.common.dto.AdminUserDto;
import uy.cargauy.common.dto.UserStatusDto;
import uy.cargauy.web.AdminUserResource;

/**
 * U3b: API del administrador a nivel HTTP.
 * A) Seguridad: cada pedido pasa por AuthenticationFilter igual que en WildFly (token, usuario actual en la base, rol).
 * B) El Resource solo traduce HTTP: le pasa al servicio el usuario del token y los datos tal cual.
 *    Las reglas (self, ultimo admin, validaciones) se prueban en AdminUserBeanTest.
 */
class AdminUserResourceTest {

    private static final String SECRET = "clave-de-prueba-para-tests-con-mas-de-32-caracteres";
    private static final Set<String> ENDPOINTS = Set.of("list", "get", "create", "addRole", "removeRole", "setActive");

    private TokenService tokenService;

    /** Usuarios tal como estan en la base; el filtro los lee en cada pedido (U3). */
    private final Map<Long, AuthenticatedUser> database = new HashMap<>();

    private final AuthenticatedUser admin = user(1L, true, List.of(Roles.ADMINISTRATOR), null);
    private final AuthenticatedUser noRoles = user(2L, true, List.of(), null);
    private final AuthenticatedUser driver = user(3L, true, List.of(Roles.DRIVER), 1L);
    private final AuthenticatedUser responsible = user(4L, true, List.of(Roles.RESPONSIBLE), 1L);
    private final AuthenticatedUser official = user(5L, true, List.of(Roles.OFFICIAL), null);
    private final AuthenticatedUser authority = user(6L, true, List.of(Roles.AUTHORITY), null);
    private final AuthenticatedUser allButAdmin = user(7L, true,
            List.of(Roles.AUTHORITY, Roles.OFFICIAL, Roles.RESPONSIBLE, Roles.DRIVER), 1L);

    // Para la parte B
    private AdminUserResource resource;
    private final List<String> calls = new ArrayList<>();
    private final List<Object[]> callArgs = new ArrayList<>();
    private final AdminUserDto fakeResult = new AdminUserDto(50L, "45678901", "x@test.uy", true,
            List.of(Roles.OFFICIAL), null, null);

    @BeforeEach
    void setUp() {
        tokenService = new TokenService(SECRET, Duration.ofHours(12));
        database.clear();
        for (AuthenticatedUser u : List.of(admin, noRoles, driver, responsible, official, authority, allButAdmin)) {
            database.put(u.getId(), u);
        }
        calls.clear();
        callArgs.clear();
        resource = new AdminUserResource();
        setField(resource, "adminUserService", recordingService());
    }

    // ------------------------------------------------------------------
    // A. Seguridad
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Los 6 endpoints de /admin/usuarios exigen ADMINISTRATOR y ninguno es publico")
    void everyEndpointRequiresAdministrator() {
        List<Method> endpoints = endpoints(AdminUserResource.class);

        assertEquals(ENDPOINTS, Set.copyOf(endpoints.stream().map(Method::getName).toList()));
        for (Method m : endpoints) {
            assertFalse(isPublic(m), m.getName() + " no deberia ser publico");
            assertEquals(Set.of(Roles.ADMINISTRATOR), allowedRoles(m), m.getName());
        }
    }

    @Test
    @DisplayName("Un administrador pasa el filtro en todos los endpoints")
    void administratorPassesEverywhere() {
        for (String endpoint : ENDPOINTS) {
            assertEquals(200, status(admin, endpoint), endpoint);
        }
    }

    @Test
    @DisplayName("Ningun otro rol entra (403), ni siquiera un usuario con todos los demas roles")
    void otherRolesAreForbidden() {
        for (AuthenticatedUser u : List.of(noRoles, driver, responsible, official, authority, allButAdmin)) {
            for (String endpoint : ENDPOINTS) {
                Response response = abortedWith(bearer(u), endpoint);
                assertEquals(403, statusOf(response), u.getRoles() + " en " + endpoint);
                assertEquals("FORBIDDEN", errorOf(response));
            }
        }
    }

    @Test
    @DisplayName("Sin token o con token invalido: 401")
    void missingOrInvalidToken() {
        assertEquals("MISSING_TOKEN", errorOf(abortedWith(null, "list")));
        assertEquals("MISSING_TOKEN", errorOf(abortedWith("Bearer ", "create")));
        assertEquals("INVALID_TOKEN", errorOf(abortedWith("Bearer no-es-un-jwt", "setActive")));
        assertEquals(401, statusOf(abortedWith("Bearer no-es-un-jwt", "setActive")));
    }

    @Test
    @DisplayName("Si al administrador le quitan el rol, su mismo token ya no entra (403)")
    void removedAdminRoleIsEffectiveImmediately() {
        String token = bearer(admin);
        assertEquals(200, statusOf(abortedWith(token, "list")));

        database.put(admin.getId(), user(admin.getId(), true, List.of(Roles.OFFICIAL), null));

        assertEquals(403, statusOf(abortedWith(token, "list")));
    }

    @Test
    @DisplayName("Si el administrador es desactivado, su mismo token recibe 401 ACCOUNT_DISABLED")
    void deactivatedAdminIsRejected() {
        String token = bearer(admin);

        database.put(admin.getId(), user(admin.getId(), false, List.of(Roles.ADMINISTRATOR), null));

        Response response = abortedWith(token, "setActive");
        assertEquals(401, statusOf(response));
        assertEquals("ACCOUNT_DISABLED", errorOf(response));
    }

    @Test
    @DisplayName("Un token que dice ADMINISTRATOR no alcanza: manda lo que dice la base (403)")
    void tokenRolesAreNotTrusted() {
        // Token firmado con la clave real pero con roles que en la base no tiene (por ejemplo, viejos)
        String token = "Bearer " + tokenService.createToken(user(driver.getId(), true, List.of(Roles.ADMINISTRATOR), 1L));

        assertEquals(403, statusOf(abortedWith(token, "create")));
    }

    // ------------------------------------------------------------------
    // B. El Resource delega en el servicio
    // ------------------------------------------------------------------

    @Test
    @DisplayName("GET /admin/usuarios: pasa el usuario del token y los filtros tal cual")
    void listDelegates() {
        List<AdminUserDto> result = resource.list("driver", Boolean.FALSE, "4567", context(admin));

        assertEquals(List.of(fakeResult), result);
        assertEquals(List.of("list"), calls);
        assertCaller(admin);
        assertEquals("driver", arg(1));
        assertEquals(Boolean.FALSE, arg(2));
        assertEquals("4567", arg(3));
    }

    @Test
    @DisplayName("GET /admin/usuarios sin filtros: llegan como null")
    void listWithoutFilters() {
        resource.list(null, null, null, context(admin));

        assertNull(arg(1));
        assertNull(arg(2));
        assertNull(arg(3));
    }

    @Test
    @DisplayName("GET /admin/usuarios/{id}: pasa el id")
    void getDelegates() {
        assertSame(fakeResult, resource.get(12L, context(admin)));
        assertEquals(List.of("get"), calls);
        assertCaller(admin);
        assertEquals(12L, arg(1));
    }

    @Test
    @DisplayName("POST /admin/usuarios: responde 201 con el usuario creado")
    void createReturns201() {
        AdminUserCreateDto data = new AdminUserCreateDto();
        data.setEmail("x@test.uy");

        Response response = resource.create(data, context(admin));

        assertEquals(201, response.getStatus());
        assertSame(fakeResult, response.getEntity());
        assertEquals(List.of("create"), calls);
        assertCaller(admin);
        assertSame(data, arg(1));
    }

    @Test
    @DisplayName("PUT y DELETE /roles/{role}: pasan el id y el rol como vinieron (el EJB lo valida)")
    void rolesDelegate() {
        resource.addRole(12L, "authority", context(admin));
        resource.removeRole(13L, "DRIVER", context(admin));

        assertEquals(List.of("addRole", "removeRole"), calls);
        assertEquals(12L, callArgs.get(0)[1]);
        assertEquals("authority", callArgs.get(0)[2]);
        assertEquals(13L, callArgs.get(1)[1]);
        assertEquals("DRIVER", callArgs.get(1)[2]);
    }

    @Test
    @DisplayName("PUT /estado: pasa el valor de active")
    void setActiveDelegates() {
        UserStatusDto body = new UserStatusDto();
        body.setActive(false);

        resource.setActive(12L, body, context(admin));

        assertEquals(List.of("setActive"), calls);
        assertEquals(12L, arg(1));
        assertEquals(Boolean.FALSE, arg(2));
    }

    @Test
    @DisplayName("PUT /estado sin cuerpo o sin active: llega null (el EJB responde 400, nunca desactiva)")
    void setActiveWithoutBodyPassesNull() {
        resource.setActive(12L, null, context(admin));
        resource.setActive(12L, new UserStatusDto(), context(admin));

        assertNull(callArgs.get(0)[2]);
        assertNull(callArgs.get(1)[2]);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private static AuthenticatedUser user(Long id, boolean active, List<String> roles, Long companyId) {
        return new AuthenticatedUser(id, "1234567" + id, "user" + id + "@mail.com", active, roles, companyId);
    }

    private String bearer(AuthenticatedUser u) {
        return "Bearer " + tokenService.createToken(u);
    }

    private int status(AuthenticatedUser u, String endpoint) {
        return statusOf(abortedWith(bearer(u), endpoint));
    }

    private static int statusOf(Response response) {
        return response == null ? 200 : response.getStatus();
    }

    private static Object errorOf(Response response) {
        return response == null ? null : ((Map<?, ?>) response.getEntity()).get("error");
    }

    /** Respuesta con la que el filtro corta el pedido, o null si lo deja pasar. */
    private Response abortedWith(String authorization, String endpoint) {
        AuthenticationFilter filter = new AuthenticationFilter();
        filter.tokenService = tokenService;
        filter.authService = authService();
        filter.resourceInfo = resourceInfo(AdminUserResource.class, method(endpoint));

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

    private static ResourceInfo resourceInfo(Class<?> resourceClass, Method method) {
        return new ResourceInfo() {
            @Override
            public Method getResourceMethod() {
                return method;
            }

            @Override
            public Class<?> getResourceClass() {
                return resourceClass;
            }
        };
    }

    private static Method method(String name) {
        return endpoints(AdminUserResource.class).stream()
                .filter(m -> m.getName().equals(name))
                .findFirst()
                .orElseThrow(() -> new AssertionError("AdminUserResource no tiene el endpoint " + name));
    }

    private static List<Method> endpoints(Class<?> resourceClass) {
        List<Method> result = new ArrayList<>();
        for (Method m : resourceClass.getDeclaredMethods()) {
            if (m.isAnnotationPresent(GET.class) || m.isAnnotationPresent(POST.class)
                    || m.isAnnotationPresent(PUT.class) || m.isAnnotationPresent(DELETE.class)) {
                result.add(m);
            }
        }
        return result;
    }

    private static boolean isPublic(Method m) {
        return m.isAnnotationPresent(PermitAll.class)
                || (!m.isAnnotationPresent(RolesAllowed.class)
                        && m.getDeclaringClass().isAnnotationPresent(PermitAll.class));
    }

    private static Set<String> allowedRoles(Method m) {
        RolesAllowed roles = m.getAnnotation(RolesAllowed.class);
        if (roles == null) {
            roles = m.getDeclaringClass().getAnnotation(RolesAllowed.class);
        }
        return roles == null ? Set.of() : Set.of(roles.value());
    }

    private static SecurityContext context(AuthenticatedUser u) {
        return new TokenSecurityContext(u, false);
    }

    private void assertCaller(AuthenticatedUser expected) {
        AuthenticatedUser caller = (AuthenticatedUser) callArgs.get(callArgs.size() - 1)[0];
        assertSame(expected, caller);
    }

    /** Argumento n de la ultima llamada al servicio (0 = usuario del token). */
    private Object arg(int n) {
        return callArgs.get(callArgs.size() - 1)[n];
    }

    /** Servicio falso: anota cada llamada y devuelve siempre el mismo usuario. */
    private AdminUserService recordingService() {
        return (AdminUserService) Proxy.newProxyInstance(
                AdminUserService.class.getClassLoader(),
                new Class<?>[] { AdminUserService.class },
                (proxy, m, args) -> {
                    calls.add(m.getName());
                    callArgs.add(args);
                    return m.getName().equals("list") ? List.of(fakeResult) : fakeResult;
                });
    }

    private static void setField(Object target, String name, Object value) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("No se pudo asignar el campo " + name, exception);
        }
    }
}