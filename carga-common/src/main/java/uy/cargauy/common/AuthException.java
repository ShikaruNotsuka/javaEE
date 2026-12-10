package uy.cargauy.common;

import jakarta.ejb.ApplicationException;

@ApplicationException(rollback = false)
public class AuthException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final AuthFailure failure;

    public AuthException(AuthFailure failure, String message) {
        super(message);
        this.failure = failure;
    }

    public AuthFailure getFailure() {
        return failure;
    }
}
