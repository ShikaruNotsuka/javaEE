package uy.cargauy.web.security;

import java.lang.reflect.Method;
import java.util.Map;

import jakarta.annotation.Priority;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import uy.cargauy.common.AuthenticatedNode;
import uy.cargauy.common.NodeAuthException;
import uy.cargauy.common.NodeAuthService;

/**
 * CU-14: autentica a los nodos periféricos en los endpoints con @NodeAuthenticated.
 * Header: "Authorization: Node <id>.<secreto>".
 */
@Provider
@Priority(Priorities.AUTHENTICATION)
@ApplicationScoped
public class NodeAuthenticationFilter implements ContainerRequestFilter {

    private static final String NODE_PREFIX = "Node ";

    @EJB
    NodeAuthService nodeAuthService;

    @Context
    ResourceInfo resourceInfo;

    @Override
    public void filter(ContainerRequestContext request) {
        NodeAuthenticated required = requiredNode(resourceInfo.getResourceMethod(), resourceInfo.getResourceClass());

        // 1. No es un endpoint de nodo (lo maneja AuthenticationFilter) o es un preflight CORS
        if (required == null || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return;
        }

        // 2. ¿Vino "Authorization: Node ..."?
        String header = request.getHeaderString(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, NODE_PREFIX, 0, NODE_PREFIX.length())) {
            abort(request, Response.Status.UNAUTHORIZED, "MISSING_NODE_CREDENTIAL",
                    "Falta la credencial del nodo (Authorization: Node <id>.<secreto>).");
            return;
        }
        String credential = header.substring(NODE_PREFIX.length()).trim();

        // 3. ¿La credencial es válida y el nodo está activo? (lo decide la base, en el EJB)
        AuthenticatedNode node;
        try {
            node = nodeAuthService.authenticate(credential);
        } catch (NodeAuthException exception) {
            abort(request, Response.Status.UNAUTHORIZED, exception.getFailure().name(), exception.getMessage());
            return;
        }

        // 4. ¿Es del tipo que pide el endpoint? (una balanza no puede mandar tracking)
        if (!required.value().name().equals(node.nodeType())) {
            abort(request, Response.Status.FORBIDDEN, "FORBIDDEN", "Este endpoint no corresponde al tipo de nodo.");
            return;
        }

        // 5. Guardar "qué nodo es" para el resto del pedido
        boolean secure = request.getSecurityContext() != null && request.getSecurityContext().isSecure();
        request.setSecurityContext(new NodeSecurityContext(node, secure));
    }

    /** La anotación del método, o si no tiene, la de la clase. null si no es un endpoint de nodo. */
    static NodeAuthenticated requiredNode(Method method, Class<?> resourceClass) {
        if (method != null && method.isAnnotationPresent(NodeAuthenticated.class)) {
            return method.getAnnotation(NodeAuthenticated.class);
        }
        return resourceClass == null ? null : resourceClass.getAnnotation(NodeAuthenticated.class);
    }

    private void abort(ContainerRequestContext request, Response.Status status, String error, String message) {
        request.abortWith(Response.status(status)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("authenticated", false, "error", error, "message", message))
                .build());
    }
}