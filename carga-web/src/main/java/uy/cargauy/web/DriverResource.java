package uy.cargauy.web;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.Dependent;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.InspectionDetectionService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.dto.AssignedTripDto;
import uy.cargauy.common.dto.EventRegistrationDto;
import uy.cargauy.common.dto.EventResponseDto;
import uy.cargauy.common.dto.EventResponseDto.EventResultDto;
import uy.cargauy.ejb.DriverBean;
import uy.cargauy.web.security.AuthenticatedPrincipal;

@Path("/chofer")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed(Roles.DRIVER)
@Dependent
public class DriverResource {

    @EJB
    private DriverBean driverBean;

    @EJB
    private InspectionDetectionService inspectionDetectionService;

    /**
     * Endpoint GET para consultar si el chofer autenticado tiene un viaje asignado activo.
     * Ruta expuesta: GET /api/chofer/viaje-asignado
     *
     * @return Response con codigo HTTP 200 (con datos), 204 (sin viajes), 401 (sin token) o 403 (sin rol DRIVER).
     */
    @GET
    @Path("/viaje-asignado")
    public Response getAssignedTrip(@Context SecurityContext securityContext) {
        AuthenticatedUser user = extractAuthenticatedUser(securityContext);
        if (user == null) {
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity(new ErrorResponseDto("UNAUTHORIZED", "Token de autenticacion ausente o invalido."))
                    .build();
        }

        Optional<AssignedTripDto> tripOpt = driverBean.getAssignedTrip(user.getId());
        if (tripOpt.isPresent()) {
            return Response.ok(tripOpt.get()).build();
        }
        return Response.noContent().build();
    }

    /**
     * Endpoint POST para registrar eventos operativos en ruta de forma idempotente.
     * Soporta lote ({ "events": [...] }) o un evento individual.
     * Ruta expuesta: POST /api/chofer/eventos
     */
    @POST
    @Path("/eventos")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response registerEvent(EventRegistrationDto dto, @Context SecurityContext securityContext) {
        AuthenticatedUser user = extractAuthenticatedUser(securityContext);
        if (user == null) {
            return Response.status(Response.Status.UNAUTHORIZED)
                    .entity(new ErrorResponseDto("UNAUTHORIZED", "Token de autenticacion ausente o invalido."))
                    .build();
        }

        if (dto == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(new ErrorResponseDto("INVALID_REQUEST", "Faltan datos de los eventos."))
                    .build();
        }

        boolean isBatch = dto.getEvents() != null && !dto.getEvents().isEmpty();
        if (!isBatch && (dto.getId() == null || dto.getTripId() == null || dto.getType() == null)) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(new ErrorResponseDto("INVALID_REQUEST", "Faltan campos obligatorios en el evento."))
                    .build();
        }

        try {
            EventResponseDto result = driverBean.registerEvent(user.getId(), dto);
            triggerAsyncDetectionForCreatedEvents(result);
            return Response.ok(result).build();
        } catch (SecurityException securityException) {
            return Response.status(Response.Status.FORBIDDEN)
                    .entity(new ErrorResponseDto("FORBIDDEN_TRIP_ACCESS", securityException.getMessage()))
                    .build();
        } catch (IllegalArgumentException illegalException) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(new ErrorResponseDto("INVALID_STATE_TRANSITION", illegalException.getMessage()))
                    .build();
        }
    }

    private void triggerAsyncDetectionForCreatedEvents(EventResponseDto result) {
        if (inspectionDetectionService == null || result == null || result.getResults() == null) {
            return;
        }
        for (EventResultDto item : result.getResults()) {
            if (item != null
                    && EventResponseDto.RESULT_CREATED.equals(item.getResult())
                    && item.getId() != null) {
                try {
                    inspectionDetectionService.evaluateTripEventAsync(UUID.fromString(item.getId()));
                } catch (IllegalArgumentException ignored) {
                    // Ignorar si el ID no es un UUID válido
                }
            }
        }
    }

    private AuthenticatedUser extractAuthenticatedUser(SecurityContext securityContext) {
        if (securityContext == null) {
            return null;
        }
        if (securityContext.getUserPrincipal() instanceof AuthenticatedPrincipal principal) {
            return principal.getUser();
        }
        return null;
    }

    public static class ErrorResponseDto {

        private final String error;
        private final String codigoError;
        private final String message;
        private final String mensaje;
        private final String timestamp;

        public ErrorResponseDto(String codigoError, String mensaje) {
            this.error = codigoError;
            this.codigoError = codigoError;
            this.message = mensaje;
            this.mensaje = mensaje;
            this.timestamp = OffsetDateTime.now().toString();
        }

        public String getError() {
            return error;
        }

        public String getCodigoError() {
            return codigoError;
        }

        public String getMessage() {
            return message;
        }

        public String getMensaje() {
            return mensaje;
        }

        public String getTimestamp() {
            return timestamp;
        }
    }
}
