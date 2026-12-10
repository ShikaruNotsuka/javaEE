package uy.cargauy.common;

import jakarta.ejb.ApplicationException;

@ApplicationException(rollback = false)
public class NodeAuthException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final NodeAuthFailure failure;

    public NodeAuthException(NodeAuthFailure failure, String message) {
        super(message);
        this.failure = failure;
    }

    public NodeAuthFailure getFailure() {
        return failure;
    }
}