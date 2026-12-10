package uy.cargauy.web;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.Dependent;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import java.util.List;
import uy.cargauy.common.InspectionCaseService;
import uy.cargauy.common.InspectionDetectionService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.dto.DefenseSubmitDto;
import uy.cargauy.common.dto.InspectionCaseCreateDto;
import uy.cargauy.common.dto.InspectionCaseDto;
import uy.cargauy.common.dto.InspectionCaseResolveDto;
import uy.cargauy.web.security.CurrentUser;

@Path("/inspection-cases")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Dependent
public class InspectionCaseResource {

    @EJB
    private InspectionCaseService inspectionCaseService;

    @EJB
    private InspectionDetectionService inspectionDetectionService;

    /**
     * GET /api/inspection-cases?status=&caseType=&vehicleId=
     * Listado de casos de fiscalización (OFFICIAL y AUTHORITY ven todos; RESPONSIBLE ve los de su empresa).
     */
    @GET
    @RolesAllowed({Roles.OFFICIAL, Roles.AUTHORITY, Roles.RESPONSIBLE})
    public List<InspectionCaseDto> listCases(
            @QueryParam("status") String status,
            @QueryParam("caseType") String caseType,
            @QueryParam("vehicleId") Long vehicleId,
            @Context SecurityContext securityContext) {
        return inspectionCaseService.listCases(
                CurrentUser.from(securityContext), status, caseType, vehicleId);
    }

    /**
     * GET /api/inspection-cases/{id}
     * Detalle de un caso de fiscalización con sus acciones registradas.
     */
    @GET
    @Path("/{id}")
    @RolesAllowed({Roles.OFFICIAL, Roles.AUTHORITY, Roles.RESPONSIBLE})
    public InspectionCaseDto getCase(
            @PathParam("id") Long caseId,
            @Context SecurityContext securityContext) {
        return inspectionCaseService.getCase(CurrentUser.from(securityContext), caseId);
    }

    /**
     * POST /api/inspection-cases
     * Alta o registro idempotente de un caso de fiscalización (OFFICIAL o AUTHORITY).
     */
    @POST
    @RolesAllowed({Roles.OFFICIAL, Roles.AUTHORITY})
    public Response createCase(
            InspectionCaseCreateDto data,
            @Context SecurityContext securityContext) {
        InspectionCaseDto created = inspectionCaseService.createOrGetCase(
                CurrentUser.from(securityContext), data);
        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    /**
     * POST /api/inspection-cases/evaluate
     * Ejecuta el motor de detección automática (CU-08, CU-09, CU-10) sobre todos
     * los pesajes, posiciones de tracking y eventos de viaje registrados en la base
     * de forma idempotente (sin duplicar casos existentes).
     */
    @POST
    @Path("/evaluate")
    @RolesAllowed({Roles.OFFICIAL, Roles.AUTHORITY, Roles.ADMINISTRATOR})
    public List<InspectionCaseDto> evaluateAllPending(@Context SecurityContext securityContext) {
        return inspectionDetectionService.evaluateAllPending(CurrentUser.from(securityContext));
    }

    /**
     * POST /api/inspection-cases/evaluate/weighing/{id}
     * Evalúa sincrónicamente e idempotentemente un pesaje específico contra CU-08, CU-09 y CU-10.
     */
    @POST
    @Path("/evaluate/weighing/{id}")
    @RolesAllowed({Roles.OFFICIAL, Roles.AUTHORITY, Roles.ADMINISTRATOR})
    public List<InspectionCaseDto> evaluateWeighing(
            @PathParam("id") Long weighingId,
            @Context SecurityContext securityContext) {
        return inspectionDetectionService.evaluateWeighing(
                CurrentUser.from(securityContext), weighingId);
    }

    /**
     * POST /api/inspection-cases/evaluate/tracking/{id}
     * Evalúa sincrónicamente e idempotentemente una posición de tracking contra CU-09 y CU-10.
     */
    @POST
    @Path("/evaluate/tracking/{id}")
    @RolesAllowed({Roles.OFFICIAL, Roles.AUTHORITY, Roles.ADMINISTRATOR})
    public List<InspectionCaseDto> evaluateTrackingPosition(
            @PathParam("id") Long trackingPositionId,
            @Context SecurityContext securityContext) {
        return inspectionDetectionService.evaluateTrackingPosition(
                CurrentUser.from(securityContext), trackingPositionId);
    }

    @POST
    @Path("/{id}/defense")
    @RolesAllowed({Roles.RESPONSIBLE})
    public InspectionCaseDto submitDefense(@PathParam("id") Long caseId, DefenseSubmitDto body,
            @Context SecurityContext securityContext) {
        return inspectionCaseService.submitDefense(CurrentUser.from(securityContext), caseId,
                body == null ? null : body.getContent());
    }

    /**
     * POST /api/inspection-cases/{id}/confirm
     * CU-23: confirma un caso de fiscalización como infracción (CONFIRMED). Solo OFFICIAL.
     */
    @POST
    @Path("/{id}/confirm")
    @RolesAllowed({Roles.OFFICIAL})
    public InspectionCaseDto confirmCase(
            @PathParam("id") Long caseId,
            InspectionCaseResolveDto body,
            @Context SecurityContext securityContext) {
        String reason = body != null ? body.getReason() : null;
        return inspectionCaseService.confirmCase(CurrentUser.from(securityContext), caseId, reason);
    }

    /**
     * POST /api/inspection-cases/{id}/dismiss
     * CU-23: desestima un caso de fiscalización (DISMISSED). Solo OFFICIAL.
     */
    @POST
    @Path("/{id}/dismiss")
    @RolesAllowed({Roles.OFFICIAL})
    public InspectionCaseDto dismissCase(
            @PathParam("id") Long caseId,
            InspectionCaseResolveDto body,
            @Context SecurityContext securityContext) {
        String reason = body != null ? body.getReason() : null;
        return inspectionCaseService.dismissCase(CurrentUser.from(securityContext), caseId, reason);
    }
}
