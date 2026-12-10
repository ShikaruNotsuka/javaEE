package uy.cargauy.web.security;

import java.security.Principal;

import jakarta.ws.rs.NotAuthorizedException;
import jakarta.ws.rs.core.SecurityContext;
import uy.cargauy.common.AuthenticatedUser;

public final class CurrentUser {

    private CurrentUser() {
    }

    /** Devuelve el usuario que el filtro dejo en el SecurityContext (sacado del token). */
    public static AuthenticatedUser from(SecurityContext securityContext) {
        Principal principal = securityContext == null ? null : securityContext.getUserPrincipal();
        if (principal instanceof AuthenticatedPrincipal authenticatedPrincipal) {
            return authenticatedPrincipal.getUser();
        }
        throw new NotAuthorizedException("Bearer");
    }
}