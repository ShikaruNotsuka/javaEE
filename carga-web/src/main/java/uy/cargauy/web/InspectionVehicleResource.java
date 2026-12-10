package uy.cargauy.web;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.Dependent;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.SecurityContext;
import java.util.List;
import uy.cargauy.common.InspectionVehicleService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.dto.InspectionVehicleDto;
import uy.cargauy.web.security.CurrentUser;

@Path("/inspection/vehicles")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed(Roles.OFFICIAL)
@Dependent
public class InspectionVehicleResource {

    @EJB
    private InspectionVehicleService inspectionVehicleService;

    public InspectionVehicleResource() {
    }

    public InspectionVehicleResource(InspectionVehicleService inspectionVehicleService) {
        this.inspectionVehicleService = inspectionVehicleService;
    }

    @GET
    public List<InspectionVehicleDto> listVehicles(
            @QueryParam("companyId") Long companyId,
            @QueryParam("sort") String sort,
            @Context SecurityContext securityContext) {
        return inspectionVehicleService.listVehicles(CurrentUser.from(securityContext), companyId, sort);
    }
}
