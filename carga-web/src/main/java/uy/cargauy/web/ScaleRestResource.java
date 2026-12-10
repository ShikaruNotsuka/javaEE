package uy.cargauy.web;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import java.time.LocalDate;
import java.util.List;

import uy.cargauy.common.Roles;
import uy.cargauy.ejb.WeighingBean;
import uy.cargauy.ejb.client.ScaleClientBean;
import uy.cargauy.ejb.dto.ScaleWeighingDto;

@Path("/balanzas")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ScaleRestResource {

    @Inject
    private ScaleClientBean scaleClientBean;

    @Inject
    private WeighingBean weighingBean;

    public ScaleRestResource() {
    }

    // Constructor requerido por los tests unitarios existentes
    public ScaleRestResource(ScaleClientBean scaleClientBean) {
        this.scaleClientBean = scaleClientBean;
    }

    public ScaleRestResource(ScaleClientBean scaleClientBean, WeighingBean weighingBean) {
        this.scaleClientBean = scaleClientBean;
        this.weighingBean = weighingBean;
    }

    @GET
    @Path("/pesajes")
    @RolesAllowed({Roles.ADMINISTRATOR, Roles.OFFICIAL})
    public Response getWeighings(
            @QueryParam("licensePlate") String licensePlate,
            @QueryParam("date") String dateStr) {

        if (licensePlate == null || licensePlate.trim().isEmpty()) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity("{\"error\": \"El parámetro 'licensePlate' es obligatorio.\"}")
                    .build();
        }

        try {
            LocalDate date = (dateStr != null && !dateStr.isEmpty()) ? LocalDate.parse(dateStr) : LocalDate.now();
            List<ScaleWeighingDto> weighings = scaleClientBean.fetchWeighings(licensePlate, date);
            
            return Response.ok(weighings).build();
        } catch (Exception e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity("{\"error\": \"Error al consultar el servicio de balanzas: " + e.getMessage() + "\"}")
                    .build();
        }
    }

    /**
     * Endpoint POST para disparar manualmente la sincronización de balanzas (Demo).
     */
    @POST
    @Path("/sincronizar")
    @RolesAllowed({Roles.ADMINISTRATOR, Roles.OFFICIAL})
    @Produces(MediaType.APPLICATION_JSON)
    public Response sincronizarBalanzas() {
        try {
            weighingBean.scheduledFetchAndSaveWeighings();
            return Response.ok("{\"message\": \"Sincronización de balanzas ejecutada correctamente\"}").build();
        } catch (Exception e) {
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                           .entity("{\"error\": \"Error al ejecutar la sincronización: " + e.getMessage() + "\"}")
                           .build();
        }
    }
}
