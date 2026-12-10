package uy.cargauy.web;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.Dependent;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.SecurityContext;
import java.util.List;
import uy.cargauy.common.InspectionParameterService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.dto.InspectionParameterDto;
import uy.cargauy.common.dto.InspectionParameterUpdateDto;
import uy.cargauy.web.security.CurrentUser;

@Path("/admin/inspection-parameters")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed(Roles.ADMINISTRATOR)
@Dependent
public class AdminInspectionParameterResource {

    @EJB
    private InspectionParameterService inspectionParameterService;

    public AdminInspectionParameterResource() {
    }

    public AdminInspectionParameterResource(InspectionParameterService inspectionParameterService) {
        this.inspectionParameterService = inspectionParameterService;
    }

    @GET
    public List<InspectionParameterDto> listParameters(@Context SecurityContext securityContext) {
        return inspectionParameterService.listParameters(CurrentUser.from(securityContext));
    }

    @GET
    @Path("/{key}")
    public InspectionParameterDto getParameter(
            @PathParam("key") String key,
            @Context SecurityContext securityContext) {
        return inspectionParameterService.getParameter(CurrentUser.from(securityContext), key);
    }

    @PUT
    @Path("/{key}")
    public InspectionParameterDto updateParameter(
            @PathParam("key") String key,
            InspectionParameterUpdateDto dto,
            @Context SecurityContext securityContext) {
        return inspectionParameterService.updateParameter(CurrentUser.from(securityContext), key, dto);
    }
}
