package uy.cargauy.web.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Field;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.NewCookie;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import uy.cargauy.common.AuthService;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.ejb.GubUyAuthService;
import uy.cargauy.web.AuthResource;
import uy.cargauy.web.AuthResource.AuthResponse;
import uy.cargauy.web.AuthResource.GubUyExchangeRequest;

/**
 * G1 / CU-01: ingreso con gub.uy seguro.
 * El callback exige un {@code state} propio, el JWT nunca va en la URL y al cliente no le llega
 * el mensaje de ninguna excepción.
 */
class GubUyLoginTests {

    private static final String SECRET = "clave-de-prueba-para-tests-de-gubuy-0123456789";
    private static final String COOKIE = "cargauy_gubuy_state";

    private final AuthenticatedUser citizen = new AuthenticatedUser(42L, "45678901", "ciudadano@gub.uy", true);

    private MutableClock clock;
    private GubUyLoginStore store;
    private GubUyAuthService gubUy;
    private AuthService authService;
    private HttpHeaders headers;
    private UriInfo uriInfo;
    private AuthResource resource;

    @BeforeEach
    void setUp() throws Exception {
        clock = new MutableClock(Instant.parse("2026-11-15T12:00:00Z"));
        store = new GubUyLoginStore(clock);
        gubUy = mock(GubUyAuthService.class);
        when(gubUy.buildAuthorizeUrl(anyString()))
                .thenAnswer(i -> "https://auth-testing.iduruguay.gub.uy/oidc/v1/authorize?state=" + i.getArgument(0));
        authService = mock(AuthService.class);
        headers = mock(HttpHeaders.class);
        uriInfo = mock(UriInfo.class);
        when(uriInfo.getBaseUri()).thenReturn(URI.create("http://localhost:8280/carga-uy/api/"));

        resource = new AuthResource();
        set(resource, "gubUyLoginStore", store);
        set(resource, "gubUyAuthService", gubUy);
        set(resource, "authService", authService);
        set(resource, "tokenService", new TokenService(SECRET, Duration.ofHours(12)));
    }

    // ------------------------------------------------------------------
    // state
    // ------------------------------------------------------------------

    @Test
    @DisplayName("El inicio guarda el state en una cookie HttpOnly y SameSite=Lax, y es el mismo que va a gub.uy")
    void loginSetsStateCookie() {
        Response response = resource.gubuyLogin("web", headers, uriInfo);

        NewCookie cookie = response.getCookies().get(COOKIE);
        assertEquals(303, response.getStatus());
        assertNotNull(cookie);
        assertTrue(cookie.isHttpOnly());
        assertEquals(NewCookie.SameSite.LAX, cookie.getSameSite());
        assertEquals("/carga-uy/api/auth/gubuy", cookie.getPath());
        assertTrue(response.getLocation().toString().endsWith("state=" + cookie.getValue()));
    }

    @Test
    @DisplayName("Detrás de HTTPS (X-Forwarded-Proto) la cookie del state es Secure y la vuelta es https")
    void httpsBehindProxy() {
        when(headers.getHeaderString("X-Forwarded-Proto")).thenReturn("https");
        when(gubUy.processCallback("codigo")).thenReturn(citizen);

        assertTrue(resource.gubuyLogin("web", headers, uriInfo).getCookies().get(COOKIE).isSecure());
        String state = startLogin("web");
        assertTrue(resource.gubuyCallback("codigo", state, state, headers, uriInfo)
                .getLocation().toString().startsWith("https://localhost:8280/carga-uy/?gubuyCode="));
    }

    @Test
    @DisplayName("Un callback con un state que no emitió el servidor da 400 y no llama a gub.uy")
    void unknownStateIsRejected() {
        Response response = resource.gubuyCallback("codigo", "inventado", "inventado", headers, uriInfo);

        assertEquals(400, response.getStatus());
        assertEquals("VALIDATION_ERROR", ((AuthResponse) response.getEntity()).getError());
        verify(gubUy, never()).processCallback(anyString());
    }

    @Test
    @DisplayName("Un callback cuyo state no coincide con la cookie del navegador da 400 (CSRF)")
    void stateMustMatchCookie() {
        String state = startLogin("web");

        assertEquals(400, resource.gubuyCallback("codigo", state, null, headers, uriInfo).getStatus());
        assertEquals(400, resource.gubuyCallback("codigo", state, "otro-state", headers, uriInfo).getStatus());
        verify(gubUy, never()).processCallback(anyString());
    }

    @Test
    @DisplayName("El state se usa una sola vez: repetir el callback da 400")
    void stateIsSingleUse() {
        when(gubUy.processCallback("codigo")).thenReturn(citizen);
        String state = startLogin("web");

        assertEquals(303, resource.gubuyCallback("codigo", state, state, headers, uriInfo).getStatus());
        assertEquals(400, resource.gubuyCallback("codigo", state, state, headers, uriInfo).getStatus());
    }

    @Test
    @DisplayName("Un state vencido (más de 10 minutos) da 400")
    void expiredStateIsRejected() {
        String state = startLogin("web");
        clock.advance(GubUyLoginStore.STATE_TTL.plusSeconds(1));

        assertEquals(400, resource.gubuyCallback("codigo", state, state, headers, uriInfo).getStatus());
        verify(gubUy, never()).processCallback(anyString());
    }

    // ------------------------------------------------------------------
    // Token fuera de la URL
    // ------------------------------------------------------------------

    @Test
    @DisplayName("La web recibe un código de un solo uso, no el JWT, y lo canjea por el token")
    void webGetsOneTimeCodeInsteadOfToken() {
        when(gubUy.processCallback("codigo")).thenReturn(citizen);
        when(authService.findById(42L)).thenReturn(citizen);
        String state = startLogin("web");

        Response callback = resource.gubuyCallback("codigo", state, state, headers, uriInfo);

        URI location = callback.getLocation();
        assertEquals(303, callback.getStatus());
        assertEquals("http://localhost:8280/carga-uy/", location.toString().substring(0, location.toString().indexOf('?')));
        assertTrue(location.getQuery().startsWith("gubuyCode="));
        assertFalse(location.toString().contains("token"));
        assertFalse(location.toString().contains("eyJ"), "No debe viajar un JWT en la URL");

        String code = location.getQuery().substring("gubuyCode=".length());
        AuthResponse exchanged = (AuthResponse) resource.gubuyExchange(exchange(code)).getEntity();
        assertTrue(exchanged.isAuthenticated());
        assertTrue(exchanged.getToken().startsWith("eyJ"));
        assertEquals(42L, exchanged.getUser().getId());
    }

    @Test
    @DisplayName("La app recibe cargauy://login?code=..., sin token")
    void appGetsOneTimeCode() {
        when(gubUy.processCallback("codigo")).thenReturn(citizen);
        String state = startLogin("app");

        URI location = resource.gubuyCallback("codigo", state, state, headers, uriInfo).getLocation();

        assertEquals("cargauy", location.getScheme());
        assertTrue(location.toString().startsWith("cargauy://login?code="));
        assertFalse(location.toString().contains("token"));
    }

    @Test
    @DisplayName("El código se canjea una sola vez y vence al minuto")
    void codeIsSingleUseAndExpires() {
        when(authService.findById(42L)).thenReturn(citizen);
        String code = store.issueCode(42L);

        assertEquals(200, resource.gubuyExchange(exchange(code)).getStatus());
        assertEquals(401, resource.gubuyExchange(exchange(code)).getStatus());

        String late = store.issueCode(42L);
        clock.advance(GubUyLoginStore.CODE_TTL.plusSeconds(1));
        assertEquals(401, resource.gubuyExchange(exchange(late)).getStatus());
        assertEquals(401, resource.gubuyExchange(exchange("inventado")).getStatus());
        assertEquals(401, resource.gubuyExchange(null).getStatus());
    }

    // ------------------------------------------------------------------
    // Errores sin detalle
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Si gub.uy falla, el cliente no recibe el mensaje de la excepción")
    void exceptionMessageIsNotExposed() {
        when(gubUy.processCallback("codigo"))
                .thenThrow(new RuntimeException("Error al obtener token de gub.uy: client_secret=SECRETO"));
        String webState = startLogin("web");
        String appState = startLogin("app");

        Response web = resource.gubuyCallback("codigo", webState, webState, headers, uriInfo);
        Response app = resource.gubuyCallback("codigo", appState, appState, headers, uriInfo);

        assertEquals("http://localhost:8280/carga-uy/?reason=gubuy", web.getLocation().toString());
        assertNull(web.getEntity());
        assertTrue(app.getLocation().toString().startsWith("cargauy://login?error=failed&message="));
        assertFalse(app.getLocation().toString().contains("SECRETO"));
        assertFalse(app.getLocation().toString().contains("client_secret"));
    }

    @Test
    @DisplayName("Una cuenta desactivada no recibe código de ingreso")
    void disabledAccountGetsNoCode() {
        when(gubUy.processCallback("codigo"))
                .thenReturn(new AuthenticatedUser(43L, "45678902", "baja@gub.uy", false));
        String state = startLogin("web");

        assertEquals("http://localhost:8280/carga-uy/?reason=disabled",
                resource.gubuyCallback("codigo", state, state, headers, uriInfo).getLocation().toString());
    }
    
    @Test
    @DisplayName("Si el inicio llega por HTTP detrás del balanceador, redirige a HTTPS sin crear state ni cookie")
    void httpBehindProxyRedirectsToHttps() {
        when(headers.getHeaderString("X-Forwarded-Proto")).thenReturn("http");
        when(uriInfo.getRequestUri())
                .thenReturn(URI.create("http://carga.example:8080/carga-uy/api/auth/gubuy/login?client=app"));

        Response response = resource.gubuyLogin("app", headers, uriInfo);

        assertEquals(303, response.getStatus());
        assertEquals("https://carga.example/carga-uy/api/auth/gubuy/login?client=app",
                response.getLocation().toString());
        assertNull(response.getCookies().get(COOKIE));
        verify(gubUy, never()).buildAuthorizeUrl(anyString());
    }

    private String startLogin(String client) {
        return resource.gubuyLogin(client, headers, uriInfo).getCookies().get(COOKIE).getValue();
    }

    private static GubUyExchangeRequest exchange(String code) {
        GubUyExchangeRequest request = new GubUyExchangeRequest();
        request.setCode(code);
        return request;
    }

    private static void set(Object target, String field, Object value) throws Exception {
        Field f = target.getClass().getDeclaredField(field);
        f.setAccessible(true);
        f.set(target, value);
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
