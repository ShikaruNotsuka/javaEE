package uy.cargauy.web.security;

import java.util.Map;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import uy.cargauy.common.ServiceException;

@Provider
public class ServiceExceptionMapper implements ExceptionMapper<ServiceException> {

    @Override
    public Response toResponse(ServiceException exception) {
        Response.Status status = switch (exception.getType()) {
            case VALIDATION -> Response.Status.BAD_REQUEST;   // 400
            case NOT_FOUND -> Response.Status.NOT_FOUND;      // 404
            case CONFLICT -> Response.Status.CONFLICT;        // 409
        };

        return Response.status(status)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("error", exception.getCode(), "message", exception.getMessage()))
                .build();
    }
}