package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.entity.AppUser;

/**
 * CU-01: ingreso con Keycloak (antes gub.uy). Un ciudadano que entra por primera vez queda
 * registrado sin roles ni empresa, igual que con el signup. La base se simula en memoria y el
 * proveedor OIDC con un servidor HTTP local.
 */
class GubUyAuthServiceTests {

    private final List<Object> persisted = new ArrayList<>();
    private final List<String> nativeQueries = new ArrayList<>();
    private GubUyAuthService service;

    private static final String ISSUER = "http://carga-keycloak:8080/realms/carga-uy";

    @BeforeEach
    void setUp() throws Exception {
        GubUyAuthService.clearDiscoveryCache();
        service = configured(ISSUER);
    }

    @AfterEach
    void tearDown() {
        GubUyAuthService.clearDiscoveryCache();
    }

    @Test
    @DisplayName("Un usuario nuevo de gub.uy queda activo, sin roles y sin empresa")
    void newCitizenHasNoRoles() {
        AuthenticatedUser user = service.findOrRegister("45678901", "ciudadano@gub.uy");

        assertEquals(1, persisted.size());
        AppUser saved = (AppUser) persisted.get(0);
        assertEquals("45678901", saved.getNationalId());
        assertEquals("ciudadano@gub.uy", saved.getEmail());
        assertTrue(user.isActive());
        assertEquals(List.of(), user.getRoles());
        assertNull(user.getCompanyId());
        assertTrue(nativeQueries.stream().allMatch(q -> q.strip().toLowerCase().startsWith("select")),
                "No debe insertar roles: " + nativeQueries);
    }

    @Test
    @DisplayName("Sin cédula en la respuesta de gub.uy no se registra a nadie")
    void missingNationalIdIsRejected() {
        assertThrows(IllegalStateException.class, () -> service.findOrRegister(" ", "x@gub.uy"));
        assertTrue(persisted.isEmpty());
    }

    @Test
    @DisplayName("La cédula se lee de numero_documento, como la manda ID Uruguay")
    void nationalIdComesFromNumeroDocumento() {
        assertEquals("45678901", GubUyAuthService.extractNationalId(Map.of(
                "sub", "5869",
                "numero_documento", " 45678901 ",
                "tipo_documento", Map.of("codigo", 68909, "nombre", "C.I."))));
    }

    @Test
    @DisplayName("Sin numero_documento no se usa el sub como cédula")
    void subIsNotUsedAsNationalId() {
        assertNull(GubUyAuthService.extractNationalId(Map.of("sub", "5869", "email", "x@gub.uy")));
        assertNull(GubUyAuthService.extractNationalId(Map.of("numero_documento", "  ")));
        assertNull(GubUyAuthService.extractNationalId(null));
    }

    // ------------------------------------------------------------------
    // Keycloak / OIDC: configuración y discovery
    // ------------------------------------------------------------------

    @Test
    @DisplayName("La configuración sale de OIDC_* y, si falta, de las GUBUY_* viejas")
    void configComesFromOidcVariablesWithGubUyFallback() {
        GubUyAuthService.OidcConfig config = GubUyAuthService.OidcConfig.fromEnvironment(Map.of(
                "OIDC_ISSUER", " http://carga-keycloak:8080/realms/carga-uy ",
                "OIDC_CLIENT_ID", "carga-app",
                "GUBUY_CLIENT_ID", "viejo",
                "GUBUY_CLIENT_SECRET", "secreto",
                "GUBUY_REDIRECT_URI", "http://localhost:8080/carga-uy/api/auth/gubuy/callback")::get);

        assertEquals("http://carga-keycloak:8080/realms/carga-uy", config.issuer());
        assertEquals("carga-app", config.clientId());
        assertEquals("secreto", config.clientSecret());
        assertEquals("http://localhost:8080/carga-uy/api/auth/gubuy/callback", config.redirectUri());
        assertEquals(GubUyAuthService.DEFAULT_SCOPE, config.scope());
        assertTrue(config.isComplete());
    }

    @Test
    @DisplayName("Sin configuración, el ingreso falla con los nombres de las variables y sin llamar a la red")
    void missingConfigurationIsReportedByName() {
        GubUyAuthService.OidcConfig config = GubUyAuthService.OidcConfig.fromEnvironment(Map.of(
                "OIDC_CLIENT_SECRET", "no-se-muestra")::get);
        GubUyAuthService unconfigured = new GubUyAuthService(config);

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> unconfigured.buildAuthorizeUrl("abc"));
        assertTrue(error.getMessage().contains("OIDC_ISSUER"), error.getMessage());
        assertTrue(error.getMessage().contains("OIDC_CLIENT_ID"), error.getMessage());
        assertTrue(error.getMessage().contains("OIDC_REDIRECT_URI"), error.getMessage());
        assertFalse(error.getMessage().contains("no-se-muestra"), error.getMessage());
    }

    @Test
    @DisplayName("El discovery da los endpoints de autorización, token y userinfo")
    void discoveryDocumentIsParsed() {
        GubUyAuthService.OidcEndpoints endpoints = GubUyAuthService.parseDiscovery(Map.of(
                "issuer", "http://localhost:8090/realms/carga-uy",
                "authorization_endpoint", "http://localhost:8090/realms/carga-uy/protocol/openid-connect/auth",
                "token_endpoint", "http://carga-keycloak:8080/realms/carga-uy/protocol/openid-connect/token",
                "userinfo_endpoint", "http://carga-keycloak:8080/realms/carga-uy/protocol/openid-connect/userinfo"));

        assertEquals("http://localhost:8090/realms/carga-uy/protocol/openid-connect/auth", endpoints.authorizationEndpoint());
        assertEquals("http://carga-keycloak:8080/realms/carga-uy/protocol/openid-connect/token", endpoints.tokenEndpoint());
        assertEquals("http://carga-keycloak:8080/realms/carga-uy/protocol/openid-connect/userinfo", endpoints.userinfoEndpoint());
    }

    @Test
    @DisplayName("Un discovery sin userinfo_endpoint se rechaza")
    void incompleteDiscoveryIsRejected() {
        assertThrows(IllegalStateException.class, () -> GubUyAuthService.parseDiscovery(Map.of(
                "authorization_endpoint", "http://kc/auth",
                "token_endpoint", "http://kc/token")));
        assertThrows(IllegalStateException.class, () -> GubUyAuthService.parseDiscovery(null));
    }

    @Test
    @DisplayName("El login va al endpoint del discovery con el cliente, la URI de vuelta, los scopes y el state")
    void authorizeUrlUsesDiscoveredEndpoint() {
        GubUyAuthService.cacheEndpoints(ISSUER, new GubUyAuthService.OidcEndpoints(
                "http://localhost:8090/realms/carga-uy/protocol/openid-connect/auth", "http://kc/token", "http://kc/userinfo"));

        String url = service.buildAuthorizeUrl("abc");

        assertTrue(url.startsWith("http://localhost:8090/realms/carga-uy/protocol/openid-connect/auth?response_type=code&"), url);
        assertTrue(url.contains("&client_id=carga-app&"), url);
        assertTrue(url.contains("&redirect_uri=http%3A%2F%2Flocalhost%3A8080%2Fcarga-uy%2Fapi%2Fauth%2Fgubuy%2Fcallback&"), url);
        assertTrue(url.contains("&scope=openid%20email%20profile&"), url);
        assertTrue(url.endsWith("&state=abc"), url);
        assertFalse(url.contains("secreto"), "El client_secret no va en la URL del navegador: " + url);
    }

    @Test
    @DisplayName("Flujo completo contra un proveedor OIDC: discovery, token, userinfo y alta por cédula")
    void callbackAgainstOidcProvider() throws Exception {
        HttpServer provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        String base = "http://127.0.0.1:" + provider.getAddress().getPort() + "/realms/carga-uy";
        List<String> tokenForms = new ArrayList<>();
        List<String> userinfoAuth = new ArrayList<>();
        provider.createContext("/realms/carga-uy/.well-known/openid-configuration", exchange -> respond(exchange,
                "{\"issuer\":\"" + base + "\",\"authorization_endpoint\":\"" + base + "/auth\","
                        + "\"token_endpoint\":\"" + base + "/token\",\"userinfo_endpoint\":\"" + base + "/userinfo\"}"));
        provider.createContext("/realms/carga-uy/token", exchange -> {
            tokenForms.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, "{\"access_token\":\"token-de-prueba\",\"token_type\":\"Bearer\"}");
        });
        provider.createContext("/realms/carga-uy/userinfo", exchange -> {
            userinfoAuth.add(exchange.getRequestHeaders().getFirst("Authorization"));
            respond(exchange, "{\"sub\":\"f3a1\",\"email\":\"ciudadano@demo.carga.uy\",\"numero_documento\":\"45678901\"}");
        });
        provider.start();
        try {
            GubUyAuthService keycloak = configured(base);

            AuthenticatedUser user = keycloak.processCallback("codigo-1");

            assertEquals("45678901", user.getNationalId());
            assertEquals("ciudadano@demo.carga.uy", user.getEmail());
            assertEquals(1, tokenForms.size());
            assertTrue(tokenForms.get(0).contains("grant_type=authorization_code"), tokenForms.get(0));
            assertTrue(tokenForms.get(0).contains("code=codigo-1"), tokenForms.get(0));
            assertTrue(tokenForms.get(0).contains("client_secret=secreto"), tokenForms.get(0));
            assertEquals(List.of("Bearer token-de-prueba"), userinfoAuth);
        } finally {
            provider.stop(0);
        }
    }

    @Test
    @DisplayName("Si el proveedor no está, falla con un error y el próximo ingreso vuelve a intentar el discovery")
    void unreachableProviderIsRetried() throws Exception {
        String base;
        try (ServerSocket socket = new ServerSocket(0)) {
            base = "http://127.0.0.1:" + socket.getLocalPort() + "/realms/carga-uy";
        }
        GubUyAuthService keycloak = configured(base);

        assertThrows(IllegalStateException.class, () -> keycloak.buildAuthorizeUrl("abc"));
        assertThrows(IllegalStateException.class, () -> keycloak.buildAuthorizeUrl("abc"));
        assertThrows(IllegalStateException.class, () -> keycloak.processCallback("codigo"));
        assertTrue(persisted.isEmpty());
    }

    private GubUyAuthService configured(String issuer) throws Exception {
        GubUyAuthService configured = new GubUyAuthService(new GubUyAuthService.OidcConfig(
                issuer, "carga-app", "secreto", "http://localhost:8080/carga-uy/api/auth/gubuy/callback",
                GubUyAuthService.DEFAULT_SCOPE));
        Field field = GubUyAuthService.class.getDeclaredField("entityManager");
        field.setAccessible(true);
        field.set(configured, emptyDatabase());
        return configured;
    }

    private static void respond(HttpExchange exchange, String json) throws java.io.IOException {
        byte[] body = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, body.length);
        exchange.getResponseBody().write(body);
        exchange.close();
    }

    private EntityManager emptyDatabase() {
        return (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[] { EntityManager.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "persist" -> {
                        persisted.add(args[0]);
                        yield null;
                    }
                    case "flush" -> null;
                    case "createQuery" -> emptyQuery();
                    case "createNativeQuery" -> {
                        nativeQueries.add((String) args[0]);
                        yield emptyQuery();
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static TypedQuery<?> emptyQuery() {
        return (TypedQuery<?>) Proxy.newProxyInstance(
                TypedQuery.class.getClassLoader(),
                new Class<?>[] { TypedQuery.class, Query.class },
                (proxy, method, args) -> switch (method.getName()) {
                    case "setParameter" -> proxy;
                    case "getResultList" -> List.of();
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }
}
