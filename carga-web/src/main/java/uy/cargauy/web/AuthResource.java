package uy.cargauy.web;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import jakarta.annotation.security.PermitAll;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.CookieParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.NewCookie;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import jakarta.ws.rs.core.UriInfo;

import uy.cargauy.common.AuthException;
import uy.cargauy.common.AuthFailure;
import uy.cargauy.common.AuthService;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.ejb.GubUyAuthService;
import uy.cargauy.web.security.AuthenticatedPrincipal;
import uy.cargauy.web.security.GubUyLoginStore;
import uy.cargauy.web.security.TokenService;

@Path("/auth")
@Produces(MediaType.APPLICATION_JSON)
@Dependent
public class AuthResource {

    static final String STATE_COOKIE = "cargauy_gubuy_state";
    static final String STATE_COOKIE_PATH = "/carga-uy/api/auth/gubuy";
    static final String APP_CALLBACK = "cargauy://login";
    static final String INVALID_STATE_MESSAGE = "El ingreso con Keycloak no es válido o venció. Volvé a intentar.";
    static final String INVALID_CODE_MESSAGE = "El código de ingreso no es válido o venció. Volvé a ingresar con Keycloak.";
    static final String GUBUY_FAILED_MESSAGE = "No se pudo ingresar con Keycloak. Volvé a intentar.";
    static final String GUBUY_CANCELLED_MESSAGE = "Se canceló el ingreso con Keycloak.";
    static final String ACCOUNT_DISABLED_MESSAGE = "Tu cuenta fue desactivada. Comunicate con un administrador.";

    private static final Logger LOG = Logger.getLogger(AuthResource.class.getName());

    @EJB
    private AuthService authService;

    @EJB
    private GubUyAuthService gubUyAuthService;

    @Inject
    private TokenService tokenService;

    @Inject
    private GubUyLoginStore gubUyLoginStore;

    @POST
    @Path("/signup")
    @PermitAll
    @Consumes(MediaType.APPLICATION_JSON)
    public Response signup(SignupRequest signupRequest) {
        try {
            AuthenticatedUser user = authService.signup(
                    signupRequest == null ? null : signupRequest.getNationalId(),
                    signupRequest == null ? null : signupRequest.getEmail(),
                    signupRequest == null ? null : signupRequest.getPassword()
            );

            return Response.status(Response.Status.CREATED)
                    .entity(authenticated(user, "Cuenta creada."))
                    .build();
        } catch (AuthException exception) {
            return errorResponse(exception);
        }
    }

    @POST
    @Path("/login")
    @PermitAll
    @Consumes(MediaType.APPLICATION_JSON)
    public Response login(LoginRequest loginRequest) {
        try {
            AuthenticatedUser user = authService.login(
                    loginRequest == null ? null : loginRequest.getEmail(),
                    loginRequest == null ? null : loginRequest.getPassword()
            );
            return Response.ok(authenticated(user, "Login correcto.")).build();
        } catch (AuthException exception) {
            return errorResponse(exception);
        }
    }

    @GET
    @Path("/me")
    public Response me(@Context SecurityContext securityContext) {
        AuthenticatedPrincipal principal = (AuthenticatedPrincipal) securityContext.getUserPrincipal();
        return Response.ok(principal.getUser()).build();
    }

    // ==========================================
    // CU-01: ingreso con Keycloak (OIDC). Reemplaza a gub.uy; las rutas /gubuy/* se mantienen
    // para no cambiar la URI de redirección ni la app móvil.
    // ==========================================

    /**
     * Inicia el ingreso: genera un {@code state} de un solo uso, lo guarda en el servidor y en una
     * cookie HttpOnly, y redirige al proveedor (Keycloak). Si el proveedor no está configurado o no
     * responde, vuelve a la pantalla de ingreso con el error, sin detalle.
     */
    @GET
    @Path("/gubuy/login")
    @PermitAll
    public Response gubuyLogin(@QueryParam("client") String client, @Context HttpHeaders headers,
                               @Context UriInfo uriInfo) {
        // Si la página llegó por HTTP a través del balanceador, se sigue por HTTPS antes de crear el
        // state: la cookie tiene que nacer en el mismo esquema por el que vuelve Keycloak (siempre https).
        if (isForwardedHttp(headers)) {
            return Response.seeOther(toHttps(uriInfo)).build();
        }
        boolean app = "app".equals(client);
        String state = gubUyLoginStore.newState(client);
        String targetUrl;
        try {
            targetUrl = gubUyAuthService.buildAuthorizeUrl(state);
        } catch (RuntimeException exception) {
            gubUyLoginStore.consumeState(state);
            LOG.log(Level.WARNING, "No se pudo iniciar el ingreso con Keycloak", exception);
            return redirectError(app, "failed", GUBUY_FAILED_MESSAGE, stateCookie("", 0, headers), uriInfo, headers);
        }
        return Response.seeOther(URI.create(targetUrl))
                .cookie(stateCookie(state, (int) GubUyLoginStore.STATE_TTL.toSeconds(), headers))
                .build();
    }

    /**
     * Retorno del proveedor. Solo acepta un {@code state} emitido por este servidor, sin vencer y que
     * coincida con la cookie del navegador. Al cliente le devuelve un código de un solo uso, nunca el JWT.
     */
    @GET
    @Path("/gubuy/callback")
    @PermitAll
    public Response gubuyCallback(@QueryParam("code") String code,
                                  @QueryParam("state") String state,
                                  @CookieParam(STATE_COOKIE) String stateCookie,
                                  @Context HttpHeaders headers,
                                  @Context UriInfo uriInfo) {
        NewCookie clearCookie = stateCookie("", 0, headers);

        // Se rechaza igual en todos los casos, pero el log dice por qué (sin escribir el state).
        if (state == null || state.isBlank()) {
            LOG.warning("Callback de Keycloak sin state en la URL");
            return invalidState(clearCookie);
        }
        
        if (stateCookie == null || stateCookie.isBlank()) {
            LOG.warning("Callback de Keycloak sin la cookie del state: el navegador no la guardó o no la mandó");
            return invalidState(clearCookie);
        }

        if (!state.equals(stateCookie)) {
            LOG.warning("Callback de Keycloak con un state distinto al de la cookie: cookie vieja o pestaña de otro intento");
            return invalidState(clearCookie);
        }

        Optional<String> client = gubUyLoginStore.consumeState(state);
        if (client.isEmpty()) {
            LOG.warning("Callback de Keycloak con un state desconocido: venció (10 min), ya se usó o carga-app se reinició");
            return invalidState(clearCookie);
        }
        
        boolean app = "app".equals(client.get());
        if (code == null || code.isBlank()) {
            return redirectError(app, "cancelled", GUBUY_CANCELLED_MESSAGE, clearCookie, uriInfo, headers);
        }

        try {
            AuthenticatedUser user = gubUyAuthService.processCallback(code);
            if (!user.isActive()) {
                return redirectError(app, "disabled", ACCOUNT_DISABLED_MESSAGE, clearCookie, uriInfo, headers);
            }
            String loginCode = gubUyLoginStore.issueCode(user.getId());
            String encoded = URLEncoder.encode(loginCode, StandardCharsets.UTF_8);
            URI target = app ? URI.create(APP_CALLBACK + "?code=" + encoded) : webHome(uriInfo, headers, "gubuyCode=" + encoded);
            return Response.seeOther(target).cookie(clearCookie).build();
        } catch (RuntimeException exception) {
            // El detalle (respuestas del proveedor, errores de base) queda solo en el log del servidor.
            LOG.log(Level.WARNING, "Falló el ingreso con Keycloak", exception);
            return redirectError(app, "failed", GUBUY_FAILED_MESSAGE, clearCookie, uriInfo, headers);
        }
    }

    /** Canjea el código de un solo uso del callback por el token de sesión. */
    @POST
    @Path("/gubuy/exchange")
    @PermitAll
    @Consumes(MediaType.APPLICATION_JSON)
    public Response gubuyExchange(GubUyExchangeRequest request) {
        Optional<Long> userId = gubUyLoginStore.consumeCode(request == null ? null : request.getCode());
        if (userId.isEmpty()) {
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity(AuthResponse.error(AuthFailure.INVALID_CREDENTIALS, INVALID_CODE_MESSAGE))
                    .build();
        }
        try {
            AuthenticatedUser user = authService.findById(userId.get());
            if (user == null || !user.isActive()) {
                return Response.status(Response.Status.UNAUTHORIZED)
                        .entity(AuthResponse.error(AuthFailure.ACCOUNT_DISABLED, ACCOUNT_DISABLED_MESSAGE))
                        .build();
            }
            return Response.ok(authenticated(user, "Login correcto.")).build();
        } catch (AuthException exception) {
            return errorResponse(exception);
        }
    }

    private Response invalidState(NewCookie clearCookie) {
        return Response.status(Response.Status.BAD_REQUEST)
                .entity(AuthResponse.error(AuthFailure.VALIDATION_ERROR, INVALID_STATE_MESSAGE))
                .cookie(clearCookie)
                .build();
    }

    private Response redirectError(boolean app, String reason, String message, NewCookie clearCookie,
                                   UriInfo uriInfo, HttpHeaders headers) {
        URI target = app
                ? URI.create(APP_CALLBACK + "?error=" + reason + "&message=" + URLEncoder.encode(message, StandardCharsets.UTF_8))
                : webHome(uriInfo, headers, "reason=" + ("disabled".equals(reason) ? "disabled" : "gubuy"));
        return Response.seeOther(target).cookie(clearCookie).build();
    }

    /**
     * Inicio de la web ({@code /carga-uy/}) como URL absoluta. Una URL relativa en la redirección la
     * resuelve el servidor contra {@code /carga-uy/api/} y termina en una ruta que no existe.
     */
    private static URI webHome(UriInfo uriInfo, HttpHeaders headers, String query) {
        URI home = uriInfo.getBaseUri().resolve("../");
        String scheme = isHttps(headers) ? "https" : home.getScheme();
        try {
            return new URI(scheme, home.getAuthority(), home.getPath(), query, null);
        } catch (java.net.URISyntaxException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static NewCookie stateCookie(String value, int maxAge, HttpHeaders headers) {
        return new NewCookie.Builder(STATE_COOKIE)
                .value(value)
                .path(STATE_COOKIE_PATH)
                .maxAge(maxAge)
                .httpOnly(true)
                .secure(isHttps(headers))
                // Lax: el navegador la manda en la redirección GET de vuelta desde el proveedor.
                .sameSite(NewCookie.SameSite.LAX)
                .build();
    }

    private static boolean isHttps(HttpHeaders headers) {
        String forwardedProto = headers == null ? null : headers.getHeaderString("X-Forwarded-Proto");
        return "https".equalsIgnoreCase(forwardedProto);
    }

    /** El balanceador avisa que el navegador entró por HTTP. Sin el header (local, sin proxy) no se fuerza nada. */
    private static boolean isForwardedHttp(HttpHeaders headers) {
        String forwardedProto = headers == null ? null : headers.getHeaderString("X-Forwarded-Proto");
        return "http".equalsIgnoreCase(forwardedProto);
    }

    /** La misma URL del pedido, en https y sin puerto (detrás del balanceador, https es el 443). */
    private static URI toHttps(UriInfo uriInfo) {
        URI current = uriInfo.getRequestUri();
        try {
            return new URI("https", current.getHost(), current.getPath(), current.getQuery(), null);
        } catch (java.net.URISyntaxException exception) {
            throw new IllegalStateException(exception);
        }
    }
    
    private AuthResponse authenticated(AuthenticatedUser user, String message) {
        String token = tokenService.createToken(user);
        return AuthResponse.authenticated(user, token, tokenService.getTtlSeconds(), message);
    }

    private Response errorResponse(AuthException exception) {
        Response.Status status = switch (exception.getFailure()) {
            case INVALID_CREDENTIALS, ACCOUNT_DISABLED -> Response.Status.UNAUTHORIZED;
            case EMAIL_ALREADY_EXISTS, NATIONAL_ID_ALREADY_EXISTS -> Response.Status.CONFLICT;
            case VALIDATION_ERROR -> Response.Status.BAD_REQUEST;
        };

        return Response.status(status)
                .entity(AuthResponse.error(exception.getFailure(), exception.getMessage()))
                .build();
    }

    public static class LoginRequest {

        private String email;
        private String password;

        public String getEmail() {
            return email;
        }

        public void setEmail(String email) {
            this.email = email;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    public static class SignupRequest extends LoginRequest {

        private String nationalId;

        public String getNationalId() { return nationalId; }
        public void setNationalId(String nationalId) { this.nationalId = nationalId; }
    }

    public static class GubUyExchangeRequest {

        private String code;

        public String getCode() { return code; }
        public void setCode(String code) { this.code = code; }
    }

    public static class AuthResponse {

        private boolean authenticated;
        private String message;
        private String error;
        private String token;
        private String tokenType;
        private Long expiresIn;
        private AuthenticatedUser user;

        public static AuthResponse authenticated(AuthenticatedUser user, String token, Long expiresIn, String message) {
            AuthResponse response = new AuthResponse();
            response.authenticated = true;
            response.user = user;
            response.token = token;
            response.tokenType = "Bearer";
            response.expiresIn = expiresIn;
            response.message = message;
            return response;
        }

        public static AuthResponse error(AuthFailure failure, String message) {
            AuthResponse response = new AuthResponse();
            response.authenticated = false;
            response.error = failure.name();
            response.message = message;
            return response;
        }

        public boolean isAuthenticated() {
            return authenticated;
        }

        public String getMessage() {
            return message;
        }

        public String getError() {
            return error;
        }

        public String getToken() {
            return token;
        }

        public String getTokenType() {
            return tokenType;
        }

        public Long getExpiresIn() {
            return expiresIn;
        }

        public AuthenticatedUser getUser() {
            return user;
        }
    }
}
