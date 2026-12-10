package uy.cargauy.common;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Identificador de correlación del request en curso (header {@value #HEADER}).
 * Permite seguir una misma operación a través de la app, el componente central y los nodos.
 *
 * El filtro de carga-web lo fija al empezar cada request y lo limpia al terminar.
 * Cualquier código que corra en ese mismo hilo (Resources y EJBs locales) lo lee con
 * {@link #current()}, por ejemplo para propagarlo en un mensaje o en una llamada a un nodo.
 */
public final class CorrelationId {

    public static final String HEADER = "X-Correlation-ID";
    /** Nombre de la propiedad en los mensajes JMS: tiene que ser un identificador Java válido (sin guiones). */
    public static final String JMS_PROPERTY = "correlationId";

    /** Letras, dígitos, punto, guion y guion bajo; evita inyectar saltos de línea en el log. */
    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9._-]{1,64}");

    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private CorrelationId() {
    }

    /** Devuelve el ID recibido si es válido; si falta o no es válido, genera uno nuevo. */
    public static String resolve(String incoming) {
        if (incoming != null) {
            String trimmed = incoming.trim();
            if (VALID.matcher(trimmed).matches()) {
                return trimmed;
            }
        }
        return UUID.randomUUID().toString();
    }

    public static Optional<String> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    public static void set(String correlationId) {
        CURRENT.set(correlationId);
    }

    public static void clear() {
        CURRENT.remove();
    }
}
