package uy.cargauy.web;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.util.LinkedHashMap;
import java.util.Map;
import uy.cargauy.ejb.ObservabilityMetricsBean;

@Path("/observability/metrics")
@Produces(MediaType.APPLICATION_JSON)
public class MetricsResource {

    @Inject
    private ObservabilityMetricsBean metricsBean;

    @GET
    public Response getMetrics() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("counters", metricsBean.snapshot());
        return Response.ok(body).build();
    }
}
