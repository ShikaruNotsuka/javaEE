package uy.cargauy.web.observability;

import java.util.logging.Level;
import java.util.logging.Logger;

import jakarta.annotation.Priority;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.container.PreMatching;
import jakarta.ws.rs.ext.Provider;
import uy.cargauy.common.CorrelationId;

/**
 * Toma el {@value CorrelationId#HEADER} del request (o genera uno), lo deja disponible en
 * {@link CorrelationId#current()}, lo devuelve en la respuesta y registra una línea por request:
 *
 * <pre>cid=4f1c... GET /api/chofer/viaje-asignado -> 200 (12 ms)</pre>
 *
 * Corre antes que el filtro de autenticación, así los 401 y 403 también quedan registrados.
 */
@Provider
@PreMatching
@Priority(Priorities.AUTHENTICATION - 100)
public class CorrelationIdFilter implements ContainerRequestFilter, ContainerResponseFilter {

    private static final Logger LOG = Logger.getLogger("uy.cargauy.requests");
    private static final String START_PROPERTY = "uy.cargauy.requestStartNanos";
    private static final String ID_PROPERTY = "uy.cargauy.correlationId";

    @Override
    public void filter(ContainerRequestContext request) {
        String correlationId = CorrelationId.resolve(request.getHeaderString(CorrelationId.HEADER));
        CorrelationId.set(correlationId);
        request.setProperty(ID_PROPERTY, correlationId);
        request.setProperty(START_PROPERTY, System.nanoTime());
    }

    @Override
    public void filter(ContainerRequestContext request, ContainerResponseContext response) {
        try {
            Object id = request.getProperty(ID_PROPERTY);
            if (!(id instanceof String correlationId)) {
                return;
            }
            response.getHeaders().putSingle(CorrelationId.HEADER, correlationId);

            if (LOG.isLoggable(Level.INFO)) {
                Object start = request.getProperty(START_PROPERTY);
                long millis = start instanceof Long nanos ? (System.nanoTime() - nanos) / 1_000_000 : -1;
                LOG.info(String.format("cid=%s %s /%s -> %d (%d ms)",
                        correlationId,
                        request.getMethod(),
                        request.getUriInfo().getPath(false).replaceFirst("^/", ""),
                        response.getStatus(),
                        millis));
            }
        } finally {
            CorrelationId.clear();
        }
    }
}
