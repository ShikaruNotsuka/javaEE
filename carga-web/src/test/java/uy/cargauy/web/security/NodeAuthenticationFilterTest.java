package uy.cargauy.web.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.security.Principal;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import uy.cargauy.common.AuthenticatedNode;
import uy.cargauy.common.NodeAuthException;
import uy.cargauy.common.NodeAuthFailure;
import uy.cargauy.common.NodeAuthService;
import uy.cargauy.common.Roles;
import uy.cargauy.entity.PeripheralNodeType;

/**
 * CU-14: tests de NodeAuthenticationFilter, sin WildFly (docs/decision-nodos.md, secciones 3.3 y 3.4).
 * NodeAuthService es de mentira: la validación contra la base la cubre NodeAuthBeanTest.
 * Los Resources de mentira están al final del archivo.
 */
class NodeAuthenticationFilterTest {

    private static final String GPS_CREDENTIAL = "101.secreto-del-gps";
    private static final String SCALE_CREDENTIAL = "201.secreto-de-la-balanza";
    private static final String DISABLED_CREDENTIAL = "301.secreto-desactivado";

    private final AuthenticatedNode gps = new AuthenticatedNode(101L, "GPS camión 7", "TRACKING", 7L);
    private final AuthenticatedNode scale = new AuthenticatedNode(201L, "Balanza Ruta 1", "SCALE", null);

    private int serviceCalls;

    // Lo que el filtro hizo con el último pedido
    private Response aborted;
    private SecurityContext installedContext;

    @BeforeEach
    void setUp() {
        serviceCalls = 0;
    }

    // ------------------------------------------------------------------
    // Cuándo interviene
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Endpoint de personas: el filtro no interviene ni consulta la base")
    void personEndpointIsNotItsBusiness() {
        assertNull(run("GET", "Bearer un-token", PersonResource.class, "list"));
        assertEquals(0, serviceCalls);
        assertNull(installedContext);
    }

    @Test
    @DisplayName("OPTIONS (preflight de CORS) pasa sin credencial")
    void optionsPasses() {
        assertNull(run("OPTIONS", null, TrackingResource.class, "ingest"));
        assertEquals(0, serviceCalls);
    }

    // ------------------------------------------------------------------
    // Credencial ausente o inválida (401)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Sin header Authorization -> 401 MISSING_NODE_CREDENTIAL, en JSON con authenticated=false")
    void missingHeader() {
        Response response = run("POST", null, TrackingResource.class, "ingest");

        assertEquals(401, response.getStatus());
        assertEquals(MediaType.APPLICATION_JSON_TYPE, response.getMediaType());
        Map<?, ?> body = (Map<?, ?>) response.getEntity();
        assertEquals(false, body.get("authenticated"));
        assertEquals("MISSING_NODE_CREDENTIAL", body.get("error"));
        assertEquals(0, serviceCalls);
    }

    @Test
    @DisplayName("Un JWT de persona (Bearer) no sirve en un endpoint de nodo -> 401 MISSING_NODE_CREDENTIAL")
    void bearerIsRejected() {
        assertEquals("MISSING_NODE_CREDENTIAL", errorOf(run("POST", "Bearer eyJ...", TrackingResource.class, "ingest")));
        assertEquals(0, serviceCalls);
    }

    @Test
    @DisplayName("Header Node con formato inválido -> 401 MISSING_NODE_CREDENTIAL")
    void malformedCredential() {
        assertEquals("MISSING_NODE_CREDENTIAL", errorOf(run("POST", "Node sin-punto", TrackingResource.class, "ingest")));
    }

    @Test
    @DisplayName("Credencial inválida -> 401 INVALID_NODE_CREDENTIAL")
    void invalidCredential() {
        Response response = run("POST", "Node 101.otro-secreto", TrackingResource.class, "ingest");

        assertEquals(401, response.getStatus());
        assertEquals("INVALID_NODE_CREDENTIAL", errorOf(response));
        assertNull(installedContext);
    }

    @Test
    @DisplayName("Nodo desactivado -> 401 NODE_DISABLED")
    void disabledNode() {
        Response response = run("POST", "Node " + DISABLED_CREDENTIAL, TrackingResource.class, "ingest");

        assertEquals(401, response.getStatus());
        assertEquals("NODE_DISABLED", errorOf(response));
    }

    // ------------------------------------------------------------------
    // Tipo de nodo (403)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Una balanza en el endpoint de tracking -> 403 FORBIDDEN, sin SecurityContext")
    void wrongNodeType() {
        Response response = run("POST", "Node " + SCALE_CREDENTIAL, TrackingResource.class, "ingest");

        assertEquals(403, response.getStatus());
        assertEquals("FORBIDDEN", errorOf(response));
        assertNull(installedContext);
    }

    @Test
    @DisplayName("La anotación del método gana a la de la clase")
    void methodAnnotationWins() {
        assertNull(run("POST", "Node " + SCALE_CREDENTIAL, MixedNodeResource.class, "scaleOnly"));
        assertEquals(403, run("POST", "Node " + GPS_CREDENTIAL, MixedNodeResource.class, "scaleOnly").getStatus());
        assertNull(run("POST", "Node " + GPS_CREDENTIAL, MixedNodeResource.class, "tracking"));
    }

    // ------------------------------------------------------------------
    // Todo bien
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Credencial válida y tipo correcto: pasa y deja un NodeSecurityContext con el nodo")
    void validCredential() {
        assertNull(run("POST", "Node " + GPS_CREDENTIAL, TrackingResource.class, "ingest", Boolean.TRUE));

        assertInstanceOf(NodeSecurityContext.class, installedContext);
        NodePrincipal principal = assertInstanceOf(NodePrincipal.class, installedContext.getUserPrincipal());
        assertEquals(gps, principal.getNode());
        assertEquals("node:101", principal.getName());
        assertEquals("Node", installedContext.getAuthenticationScheme());
        assertTrue(installedContext.isSecure());
    }

    @Test
    @DisplayName("Un nodo nunca tiene roles de persona")
    void nodeHasNoPersonRoles() {
        run("POST", "Node " + GPS_CREDENTIAL, TrackingResource.class, "ingest");

        assertFalse(installedContext.isUserInRole(Roles.ADMINISTRATOR));
    }

    @Test
    @DisplayName("El prefijo Node no distingue mayúsculas")
    void prefixIsCaseInsensitive() {
        assertNull(run("POST", "node " + GPS_CREDENTIAL, TrackingResource.class, "ingest"));
    }

    // ------------------------------------------------------------------
    // Convivencia con AuthenticationFilter (sección 3.4)
    // ------------------------------------------------------------------

    @Test
    @DisplayName("AuthenticationFilter (JWT) saltea los endpoints de nodo: no pide Bearer")
    void jwtFilterSkipsNodeEndpoints() {
        AuthenticationFilter jwtFilter = new AuthenticationFilter();
        jwtFilter.resourceInfo = resourceInfo(TrackingResource.class, method(TrackingResource.class, "ingest"));

        aborted = null;
        jwtFilter.filter(request("POST", "Node " + GPS_CREDENTIAL, Boolean.FALSE));

        assertNull(aborted);
    }

    // ------------------------------------------------------------------
    // Ayudantes
    // ------------------------------------------------------------------

    private Response run(String httpMethod, String authorization, Class<?> resource, String methodName) {
        return run(httpMethod, authorization, resource, methodName, Boolean.FALSE);
    }

    private Response run(String httpMethod, String authorization, Class<?> resource, String methodName, Boolean secure) {
        NodeAuthenticationFilter filter = new NodeAuthenticationFilter();
        filter.nodeAuthService = nodeAuthService();
        filter.resourceInfo = resourceInfo(resource, method(resource, methodName));

        aborted = null;
        installedContext = null;
        filter.filter(request(httpMethod, authorization, secure));
        return aborted;
    }

    private static String errorOf(Response response) {
        return response == null ? null : (String) ((Map<?, ?>) response.getEntity()).get("error");
    }

    /** NodeAuthService de mentira: reconoce tres credenciales fijas. */
    private NodeAuthService nodeAuthService() {
        return new NodeAuthService() {
            @Override
            public AuthenticatedNode authenticate(String credential) {
                serviceCalls++;
                if (credential == null || !credential.contains(".")) {
                    throw new NodeAuthException(NodeAuthFailure.MISSING_NODE_CREDENTIAL, "Formato inválido.");
                }
                return switch (credential) {
                    case GPS_CREDENTIAL -> gps;
                    case SCALE_CREDENTIAL -> scale;
                    case DISABLED_CREDENTIAL ->
                            throw new NodeAuthException(NodeAuthFailure.NODE_DISABLED, "El nodo está desactivado.");
                    default ->
                            throw new NodeAuthException(NodeAuthFailure.INVALID_NODE_CREDENTIAL, "Credencial de nodo inválida.");
                };
            }

            @Override
            public boolean ownsVehicle(Long nodeVehicleId, String licensePlate) {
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
            @Override public Method getResourceMethod() { return method; }
            @Override public Class<?> getResourceClass() { return resource; }
        };
    }

    private static Method method(Class<?> resource, String name) {
        try {
            return resource.getDeclaredMethod(name);
        } catch (NoSuchMethodException exception) {
            throw new AssertionError(resource.getSimpleName() + " no tiene el método " + name, exception);
        }
    }

    // ------------------------------------------------------------------
    // Resources de mentira
    // ------------------------------------------------------------------

    @NodeAuthenticated(PeripheralNodeType.TRACKING)
    static class TrackingResource {
        public void ingest() { }
    }

    @NodeAuthenticated(PeripheralNodeType.TRACKING)
    static class MixedNodeResource {
        public void tracking() { }

        @NodeAuthenticated(PeripheralNodeType.SCALE)
        public void scaleOnly() { }
    }

    static class PersonResource {
        @RolesAllowed(Roles.ADMINISTRATOR)
        public void list() { }
    }
}