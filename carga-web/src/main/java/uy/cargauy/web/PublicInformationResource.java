package uy.cargauy.web;

import jakarta.annotation.security.PermitAll;
import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import uy.cargauy.ejb.PublicInformationBean;

@Path("/public")
@Produces(MediaType.APPLICATION_JSON)
@Dependent
public class PublicInformationResource {
    @Inject
    private PublicInformationBean publicInformation;

    @GET
    @Path("/companies/{registrationNumber}/permits")
    @PermitAll
    public Response permits(@PathParam("registrationNumber") String registrationNumber) {
        return Response.ok(publicInformation.permits(registrationNumber))
                .header("Cache-Control", "no-store").build();
    }

    @GET
    @Path("/statistics")
    @PermitAll
    public Response statistics(@QueryParam("year") String year) {
        return Response.ok(publicInformation.statistics(year))
                .header("Cache-Control", "no-store").build();
    }
}
