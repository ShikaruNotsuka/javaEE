package uy.cargauy.web;

import java.util.List;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import uy.cargauy.common.Roles;
import uy.cargauy.common.TripService;
import uy.cargauy.common.dto.DriverLinkDto;
import uy.cargauy.common.dto.EventItemDto;
import uy.cargauy.common.dto.TripCreateDto;
import uy.cargauy.common.dto.TripDto;
import uy.cargauy.ejb.CompanyBean;
import uy.cargauy.web.security.CurrentUser;

@Path("/empresa")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed(Roles.RESPONSIBLE)
@Dependent
public class TripResource {

    @EJB
    private TripService tripService;

    @Inject
    private CompanyBean companyBean;

    /** GET /api/empresa/viajes → 200 con la lista de viajes de la empresa */
    @GET
    @Path("/viajes")
    public List<TripDto> list(@Context SecurityContext securityContext) {
        return tripService.list(CurrentUser.from(securityContext));
    }

    /** POST /api/empresa/viajes → 201 con la guia y el viaje creados */
    @POST
    @Path("/viajes")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response create(TripCreateDto data, @Context SecurityContext securityContext) {
        TripDto created = tripService.create(CurrentUser.from(securityContext), data);
        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    /** GET /api/empresa/viajes/{id}/events → 200 con los eventos del viaje (B7) */
    @GET
    @Path("/viajes/{id}/events")
    public Response getTripEventsForCompany(@PathParam("id") Long tripId, @Context SecurityContext securityContext) {
        // 404 y 403 los arman ServiceExceptionMapper y AccessDeniedExceptionMapper.
        List<EventItemDto> events = tripService.getTripEventsForCompanyResponsible(
                CurrentUser.from(securityContext).getId(), tripId);
        return Response.ok(events).build();
    }

    /** Alias en español: GET /api/empresa/viajes/{id}/eventos → 200 con los eventos del viaje (B7) */
    @GET
    @Path("/viajes/{id}/eventos")
    public Response getTripEvents(@PathParam("id") Long tripId, @Context SecurityContext securityContext) {
        return getTripEventsForCompany(tripId, securityContext);
    }

    /** GET /api/empresa/choferes → 200 con los choferes activos vinculados a la empresa */
    @GET
    @Path("/choferes")
    public List<TripDto.DriverRef> listDrivers(@Context SecurityContext securityContext) {
        return tripService.listDrivers(CurrentUser.from(securityContext));
    }

    /** POST /api/empresa/choferes → 204 vinculando un chofer por cédula (U5 / W11) */
    @POST
    @Path("/choferes")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response linkDriver(DriverLinkDto dto, @Context SecurityContext securityContext) {
        companyBean.linkDriverToCompany(CurrentUser.from(securityContext), dto == null ? null : dto.getDocument());
        return Response.status(Response.Status.NO_CONTENT).build();
    }

    /** DELETE /api/empresa/choferes/{driverId} → 204 desvinculando al chofer (U5 / W11) */
    @DELETE
    @Path("/choferes/{driverId}")
    public Response unlinkDriver(@PathParam("driverId") Long driverId, @Context SecurityContext securityContext) {
        companyBean.unlinkDriverFromCompany(CurrentUser.from(securityContext), driverId);
        return Response.status(Response.Status.NO_CONTENT).build();
    }
}
