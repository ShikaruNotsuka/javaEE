package uy.cargauy.web;

import java.util.Map;

import jakarta.annotation.security.PermitAll;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.Dependent;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import uy.cargauy.common.DatabaseHealthService;

@Path("/health")
@Produces(MediaType.APPLICATION_JSON)
@PermitAll
@Dependent
public class HealthResource {

    @EJB
    private DatabaseHealthService databaseHealthService;

    @GET
    public Response health() {
        boolean databaseUp = databaseHealthService.isDatabaseAvailable();

        Map<String, String> body = Map.of(
                "status", databaseUp ? "UP" : "DEGRADED",
                "database", databaseUp ? "UP" : "DOWN"
        );

        return Response.status(databaseUp
                ? Response.Status.OK
                : Response.Status.SERVICE_UNAVAILABLE)
                .entity(body)
                .build();
    }
}
