package uy.cargauy.ejb;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.logging.Logger;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import com.fasterxml.jackson.databind.ObjectMapper;

import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.entity.AppUser;

/**
 * CU-01: ingreso con un proveedor OpenID Connect. En la semana 6 gub.uy se reemplazó por Keycloak
 * (realm {@code carga-uy}), pero el flujo es el mismo y sirve para cualquier proveedor OIDC.
 *
 * <p>Las URL del proveedor no van fijas: se leen del <em>discovery</em>
 * ({@code <OIDC_ISSUER>/.well-known/openid-configuration}) la primera vez que se usan y quedan en caché.
 * La cédula sale del claim {@code numero_documento}, igual que en ID Uruguay.</p>
 */
@Stateless
public class GubUyAuthService {

    private static final Logger LOG = Logger.getLogger(GubUyAuthService.class.getName());

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    /**
     * Scopes estándar de Keycloak. El claim {@code numero_documento} lo agrega un mapper del cliente
     * {@code carga-app}, así que no hace falta un scope propio. Para ID Uruguay se puede usar
     * {@code OIDC_SCOPE=openid personal_info email document}.
     */
    static final String DEFAULT_SCOPE = "openid email profile";

    /** Endpoints del discovery, compartidos entre instancias del EJB, por issuer. */
    private static final Map<String, OidcEndpoints> DISCOVERY_CACHE = new ConcurrentHashMap<>();

    private final OidcConfig config;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public GubUyAuthService() {
        this(OidcConfig.fromEnvironment(System::getenv));
    }

    GubUyAuthService(OidcConfig config) {
        this.config = config;
    }

    public String buildAuthorizeUrl(String state) {
        String authorizationEndpoint = endpoints().authorizationEndpoint();
        return authorizationEndpoint
                + (authorizationEndpoint.contains("?") ? "&" : "?")
                + "response_type=code"
                + "&client_id=" + encode(config.clientId())
                + "&redirect_uri=" + encode(config.redirectUri())
                + "&scope=" + encode(config.scope()).replace("+", "%20")
                + "&state=" + encode(state);
    }

    public AuthenticatedUser processCallback(String code) {
        try {
            OidcEndpoints endpoints = endpoints();

            // 1. Intercambiar el código por el access_token
            String formData = "grant_type=authorization_code"
                    + "&code=" + encode(code)
                    + "&redirect_uri=" + encode(config.redirectUri())
                    + "&client_id=" + encode(config.clientId())
                    + "&client_secret=" + encode(config.clientSecret());

            HttpRequest tokenRequest = HttpRequest.newBuilder()
                    .uri(URI.create(endpoints.tokenEndpoint()))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(formData))
                    .build();

            HttpResponse<String> tokenResponse = httpClient.send(tokenRequest, HttpResponse.BodyHandlers.ofString());
            if (tokenResponse.statusCode() != 200) {
                throw new IllegalStateException("Error al obtener el token del proveedor OIDC: " + tokenResponse.body());
            }

            Map<String, Object> tokenMap = objectMapper.readValue(tokenResponse.body(), Map.class);
            String accessToken = (String) tokenMap.get("access_token");

            // 2. Consultar userinfo con el access_token obtenido
            HttpRequest userRequest = HttpRequest.newBuilder()
                    .uri(URI.create(endpoints.userinfoEndpoint()))
                    .timeout(Duration.ofSeconds(10))
                    .header("Authorization", "Bearer " + accessToken)
                    .GET()
                    .build();

            HttpResponse<String> userResponse = httpClient.send(userRequest, HttpResponse.BodyHandlers.ofString());
            if (userResponse.statusCode() != 200) {
                throw new IllegalStateException("Error al obtener el userinfo del proveedor OIDC: " + userResponse.body());
            }

            Map<String, Object> userMap = objectMapper.readValue(userResponse.body(), Map.class);
            String nationalId = extractNationalId(userMap);
            Object emailClaim = userMap.get("email");
            String email = emailClaim != null ? emailClaim.toString() : null;

            // 3. Buscar o registrar automáticamente al usuario en la base de datos local
            return findOrRegister(nationalId, email);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Se interrumpió el ingreso con el proveedor OIDC.", e);
        } catch (Exception e) {
            throw new IllegalStateException("Falló la autenticación OIDC: " + e.getMessage(), e);
        }
    }

    /**
     * Endpoints del proveedor. Si el discovery falla no se guarda nada en la caché, así se
     * reintenta en el próximo ingreso (por ejemplo, si Keycloak todavía estaba arrancando).
     */
    OidcEndpoints endpoints() {
        if (!config.isComplete()) {
            throw new IllegalStateException("Falta configurar el ingreso OIDC: " + config.missing());
        }
        return DISCOVERY_CACHE.computeIfAbsent(config.issuer(), this::discover);
    }

    private OidcEndpoints discover(String issuer) {
        URI uri = URI.create(stripTrailingSlash(issuer) + "/.well-known/openid-configuration");
        try {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(10))
                    .header("Accept", "application/json")
                    .GET()
                    .build();
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("El discovery de " + uri + " respondió " + response.statusCode());
            }
            OidcEndpoints endpoints = parseDiscovery(objectMapper.readValue(response.body(), Map.class));
            LOG.info(() -> "Proveedor OIDC configurado desde " + uri);
            return endpoints;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Se interrumpió el discovery de " + uri, e);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo leer el discovery de " + uri + ": " + e.getMessage(), e);
        }
    }

    /** Lee los tres endpoints que usa el flujo de código. Falla si falta alguno. */
    static OidcEndpoints parseDiscovery(Map<String, Object> document) {
        if (document == null) {
            throw new IllegalStateException("El discovery del proveedor OIDC vino vacío.");
        }
        return new OidcEndpoints(
                requiredUrl(document, "authorization_endpoint"),
                requiredUrl(document, "token_endpoint"),
                requiredUrl(document, "userinfo_endpoint"));
    }

    private static String requiredUrl(Map<String, Object> document, String key) {
        Object value = document.get(key);
        if (value == null || value.toString().isBlank()) {
            throw new IllegalStateException("El discovery del proveedor OIDC no trae " + key + ".");
        }
        return value.toString().trim();
    }

    /** Para los tests: vacía la caché del discovery. */
    static void clearDiscoveryCache() {
        DISCOVERY_CACHE.clear();
    }

    /** Para los tests: precarga los endpoints de un issuer sin llamar a la red. */
    static void cacheEndpoints(String issuer, OidcEndpoints endpoints) {
        DISCOVERY_CACHE.put(issuer, endpoints);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value != null ? value : "", StandardCharsets.UTF_8);
    }

    private static String stripTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    /** Endpoints del proveedor que usa el flujo de código. */
    record OidcEndpoints(String authorizationEndpoint, String tokenEndpoint, String userinfoEndpoint) {
    }

    /**
     * Configuración del cliente OIDC, tomada de variables de entorno. Las {@code GUBUY_*} se aceptan
     * como respaldo para no romper los {@code .env} que ya existen.
     */
    record OidcConfig(String issuer, String clientId, String clientSecret, String redirectUri, String scope) {

        static OidcConfig fromEnvironment(Function<String, String> env) {
            String scope = firstNonBlank(env.apply("OIDC_SCOPE"));
            return new OidcConfig(
                    firstNonBlank(env.apply("OIDC_ISSUER")),
                    firstNonBlank(env.apply("OIDC_CLIENT_ID"), env.apply("GUBUY_CLIENT_ID")),
                    firstNonBlank(env.apply("OIDC_CLIENT_SECRET"), env.apply("GUBUY_CLIENT_SECRET")),
                    firstNonBlank(env.apply("OIDC_REDIRECT_URI"), env.apply("GUBUY_REDIRECT_URI")),
                    scope != null ? scope : DEFAULT_SCOPE);
        }

        boolean isComplete() {
            return missing().isEmpty();
        }

        /** Nombres de las variables que faltan, para el log (nunca los valores). */
        List<String> missing() {
            List<String> missing = new ArrayList<>();
            if (issuer == null) {
                missing.add("OIDC_ISSUER");
            }
            if (clientId == null) {
                missing.add("OIDC_CLIENT_ID");
            }
            if (clientSecret == null) {
                missing.add("OIDC_CLIENT_SECRET");
            }
            if (redirectUri == null) {
                missing.add("OIDC_REDIRECT_URI");
            }
            return missing;
        }

        private static String firstNonBlank(String... values) {
            for (String value : values) {
                if (value != null && !value.isBlank()) {
                    return value.trim();
                }
            }
            return null;
        }
    }

    /**
     * Devuelve la cédula del claim {@code numero_documento}, como la manda ID Uruguay y como la
     * publica el realm de Keycloak. No se usa el {@code sub} como respaldo: es un
     * identificador interno del proveedor, no la cédula, y registraría una cuenta nueva que no coincide
     * con la del usuario.
     */
    static String extractNationalId(Map<String, Object> userInfo) {
        if (userInfo == null) {
            return null;
        }
        Object value = userInfo.get("numero_documento");
        if (value == null) {
            return null;
        }
        String nationalId = value.toString().trim();
        return nationalId.isEmpty() ? null : nationalId;
    }

    /**
     * Busca al usuario por cédula o lo registra. Un usuario nuevo queda sin roles ni empresa,
     * igual que con el signup (CU-01): los roles los asigna después un administrador o funcionario.
     */
    AuthenticatedUser findOrRegister(String nationalId, String email) {
        if (nationalId == null || nationalId.isBlank()) {
            throw new IllegalStateException("El proveedor de identidad no devolvió la cédula del usuario.");
        }
        return toAuthenticatedUser(findOrCreateUser(nationalId.trim(), email));
    }

    private AppUser findOrCreateUser(String nationalId, String email) {
        List<AppUser> results = entityManager.createQuery(
                "select u from AppUser u where u.nationalId = :nationalId", AppUser.class)
                .setParameter("nationalId", nationalId)
                .getResultList();

        if (!results.isEmpty()) {
            return results.get(0);
        }

        AppUser newUser = new AppUser();
        newUser.setNationalId(nationalId);
        newUser.setEmail(email != null ? email : "ciudadano_" + nationalId + "@gub.uy");
        newUser.setActive(true);

        entityManager.persist(newUser);
        entityManager.flush();
        return newUser;
    }

    private AuthenticatedUser toAuthenticatedUser(AppUser user) {
        return new AuthenticatedUser(
                user.getId(),
                user.getNationalId(),
                user.getEmail(),
                user.isActive(),
                findRoles(user.getId()),
                findCompanyId(user.getId())
        );
    }

    private List<String> findRoles(Long userId) {
        List<?> rows = entityManager.createNativeQuery("""
                select cast(r.role as text)
                from app_user_role ur
                join app_role r on r.id = ur.role_id
                where ur.user_id = ?1
                """)
                .setParameter(1, userId)
                .getResultList();
        return rows.stream().map(Object::toString).toList();
    }

    private Long findCompanyId(Long userId) {
        List<?> rows = entityManager.createNativeQuery(
                "select m.company_id from company_membership m where m.user_id = ?1")
                .setParameter(1, userId)
                .getResultList();
        return rows.isEmpty() ? null : ((Number) rows.get(0)).longValue();
    }
}
