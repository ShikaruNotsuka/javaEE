package uy.cargauy.web;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.Dependent;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import uy.cargauy.common.MonitoringService;
import uy.cargauy.common.Roles;
import uy.cargauy.web.security.CurrentUser;

@Path("/monitoring/trips")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed(Roles.OFFICIAL)
@Dependent
public class MonitoringResource {
    @EJB
    private MonitoringService monitoringService;

    @GET
    public Response list(@QueryParam("status") String status, @QueryParam("companyId") String companyId,
            @QueryParam("from") String from, @QueryParam("to") String to,
            @QueryParam("page") String page, @QueryParam("size") String size, @Context SecurityContext context) {
        return Response.ok(monitoringService.list(CurrentUser.from(context), status, companyId, from, to, page, size))
                .header("Cache-Control", "no-store").build();
    }

    @GET
    @Path("/{id: [0-9]+}")
    public Response detail(@PathParam("id") Long id, @Context SecurityContext context) {
        return Response.ok(monitoringService.detail(CurrentUser.from(context), id))
                .header("Cache-Control", "no-store").build();
    }
}
