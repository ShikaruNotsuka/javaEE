package uy.cargauy.web;

import java.util.List;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.Dependent;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import uy.cargauy.common.Roles;
import uy.cargauy.common.VehicleService;
import uy.cargauy.common.dto.VehicleDto;
import uy.cargauy.web.security.CurrentUser;

@Path("/empresa/vehiculos")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed(Roles.RESPONSIBLE)
@Dependent
public class VehicleResource {

    @EJB
    private VehicleService vehicleService;

    /** GET /api/empresa/vehiculos → 200 con la lista (o []) */
    @GET
    public List<VehicleDto> list(@Context SecurityContext securityContext) {
        return vehicleService.list(CurrentUser.from(securityContext));
    }

    /** POST /api/empresa/vehiculos → 201 con el vehiculo creado */
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response create(VehicleDto data, @Context SecurityContext securityContext) {
        VehicleDto created = vehicleService.create(CurrentUser.from(securityContext), data);
        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    /** PUT /api/empresa/vehiculos/{id} → 200 con el vehiculo actualizado */
    @PUT
    @Path("/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    public VehicleDto update(@PathParam("id") Long id, VehicleDto data,
                             @Context SecurityContext securityContext) {
        return vehicleService.update(CurrentUser.from(securityContext), id, data);
    }

    /** DELETE /api/empresa/vehiculos/{id} → 204 sin contenido */
    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") Long id, @Context SecurityContext securityContext) {
        vehicleService.delete(CurrentUser.from(securityContext), id);
        return Response.noContent().build();
    }
}