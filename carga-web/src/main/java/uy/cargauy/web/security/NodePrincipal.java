package uy.cargauy.web.security;

import java.security.Principal;

import uy.cargauy.common.AuthenticatedNode;

public class NodePrincipal implements Principal {

    private final AuthenticatedNode node;

    public NodePrincipal(AuthenticatedNode node) {
        this.node = node;
    }
    
    /*el prefijo "node:" es para diferenciar un AuthenticatedNode de un AuthenticatedPrincipal */
    @Override
    public String getName() {
        return "node:" + node.id();
    }

    public AuthenticatedNode getNode() {
        return node;
    }
}