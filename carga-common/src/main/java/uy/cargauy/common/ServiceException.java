package uy.cargauy.common;

import jakarta.ejb.ApplicationException;

@ApplicationException(rollback = true)
public class ServiceException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public enum Type {
        VALIDATION,   // datos invalidos         -> 400
        NOT_FOUND,    // no existe (o no es suyo) -> 404
        CONFLICT      // choca con otro dato      -> 409
    }
    private final Type type;
    private final String code;

    public ServiceException(Type type, String code, String message) {
        super(message);
        this.type = type;
        this.code = code;
    }

    public static ServiceException validation(String message) {
        return new ServiceException(Type.VALIDATION, "VALIDATION_ERROR", message);
    }

    public static ServiceException notFound(String message) {
        return new ServiceException(Type.NOT_FOUND, "NOT_FOUND", message);
    }

    public static ServiceException conflict(String code, String message) {
        return new ServiceException(Type.CONFLICT, code, message);
    }

    public Type getType() {
        return type;
    }

    public String getCode() {
        return code;
    }
}    