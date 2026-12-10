package uy.cargauy.web.security;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.enterprise.context.ApplicationScoped;

/**
 * Estado del ingreso con gub.uy (CU-01) entre el inicio, el callback y el canje del token.
 *
 * <ul>
 *   <li>{@code state}: se genera al iniciar el ingreso, vence a los 10 minutos y se usa una sola vez.
 *       El callback solo se acepta si trae un {@code state} emitido por este servidor (protección CSRF).</li>
 *   <li>Código de ingreso: reemplaza al JWT en la URL de retorno. Vence al minuto y se canjea una sola
 *       vez en {@code POST /api/auth/gubuy/exchange}, así el token nunca queda en la URL ni en el historial.</li>
 * </ul>
 *
 * Se guarda en memoria: alcanza para un único WildFly. Si se reinicia el servidor en medio de un
 * ingreso, el usuario solo tiene que volver a intentar.
 */
@ApplicationScoped
public class GubUyLoginStore {

    public static final Duration STATE_TTL = Duration.ofMinutes(10);
    public static final Duration CODE_TTL = Duration.ofSeconds(60);

    private static final SecureRandom RANDOM = new SecureRandom();

    private final Map<String, Pending<String>> states = new ConcurrentHashMap<>();
    private final Map<String, Pending<Long>> codes = new ConcurrentHashMap<>();
    private final Clock clock;

    public GubUyLoginStore() {
        this(Clock.systemUTC());
    }

    public GubUyLoginStore(Clock clock) {
        this.clock = clock;
    }

    /** Crea un {@code state} nuevo para el cliente indicado ("web" o "app"). */
    public String newState(String client) {
        purgeExpired();
        String state = randomToken();
        states.put(state, new Pending<>("app".equalsIgnoreCase(client) ? "app" : "web", expiry(STATE_TTL)));
        return state;
    }

    /** Consume el {@code state}: devuelve el cliente si existía y no venció. Un segundo uso falla. */
    public Optional<String> consumeState(String state) {
        return consume(states, state);
    }

    /** Emite un código de ingreso de un solo uso para el usuario. */
    public String issueCode(Long userId) {
        purgeExpired();
        String code = randomToken();
        codes.put(code, new Pending<>(userId, expiry(CODE_TTL)));
        return code;
    }

    /** Consume el código: devuelve el id del usuario si existía y no venció. Un segundo uso falla. */
    public Optional<Long> consumeCode(String code) {
        return consume(codes, code);
    }

    private <T> Optional<T> consume(Map<String, Pending<T>> map, String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        Pending<T> pending = map.remove(key);
        if (pending == null || !clock.instant().isBefore(pending.expiresAt())) {
            return Optional.empty();
        }
        return Optional.of(pending.value());
    }

    private Instant expiry(Duration ttl) {
        return clock.instant().plus(ttl);
    }

    private void purgeExpired() {
        Instant now = clock.instant();
        states.values().removeIf(p -> !now.isBefore(p.expiresAt()));
        codes.values().removeIf(p -> !now.isBefore(p.expiresAt()));
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private record Pending<T>(T value, Instant expiresAt) {
    }
}
