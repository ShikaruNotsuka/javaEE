package uy.cargauy.web.security;

import java.security.Principal;

import jakarta.ws.rs.core.SecurityContext;
import uy.cargauy.common.AuthenticatedNode;

public class NodeSecurityContext implements SecurityContext {

    private final NodePrincipal principal;
    private final boolean secure;

    public NodeSecurityContext(AuthenticatedNode node, boolean secure) {
        this.principal = new NodePrincipal(node);
        this.secure = secure;
    }

    @Override
    public Principal getUserPrincipal() {
        return principal;
    }

    // Un nodo no tiene roles de persona
    @Override
    public boolean isUserInRole(String role) {
        return false;
    }

    @Override
    public boolean isSecure() {
        return secure;
    }

    @Override
    public String getAuthenticationScheme() {
        return "Node";
    }
}