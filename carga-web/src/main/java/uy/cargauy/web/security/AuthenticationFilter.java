package uy.cargauy.web.security;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;

import jakarta.annotation.Priority;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.Priorities;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import jakarta.ws.rs.container.ResourceInfo;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.Provider;
import uy.cargauy.common.AuthService;
import uy.cargauy.common.AuthenticatedUser;

@Provider
@Priority(Priorities.AUTHENTICATION)
@ApplicationScoped
public class AuthenticationFilter implements ContainerRequestFilter {
    private static final String BEARER_PREFIX = "Bearer ";

    @Inject
    TokenService tokenService;

    @EJB
    AuthService authService;

    @Context
    ResourceInfo resourceInfo;

    @Override
    public void filter(ContainerRequestContext request) {
        Method method = resourceInfo.getResourceMethod();
        Class<?> resourceClass = resourceInfo.getResourceClass();

        // 1. Endpoints publicos, preflight CORS (OPTIONS) o de nodos (CU-14, los valida NodeAuthenticationFilter)
        if ("OPTIONS".equalsIgnoreCase(request.getMethod()) || method == null || isPublic(method, resourceClass ) || NodeAuthenticationFilter.requiredNode(method, resourceClass) != null) {
            return;
        }
        // 2. ¿Vino el header "Authorization: Bearer ..."?
        String header = request.getHeaderString(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            abort(request, Response.Status.UNAUTHORIZED, "MISSING_TOKEN", "Falta el token de autenticacion.");
            return;
        }
        String rawToken = header.substring(BEARER_PREFIX.length()).trim();
        if (rawToken.isEmpty()) {
            abort(request, Response.Status.UNAUTHORIZED, "MISSING_TOKEN", "Falta el token de autenticacion.");
            return;
        }
        // 3. ¿El token es valido? (firma, emisor y vencimiento)
        AuthenticatedUser validTokenUser;
        try {
            validTokenUser = tokenService.verify(rawToken);
        } catch (InvalidTokenException exception) {
            abort(request, Response.Status.UNAUTHORIZED, "INVALID_TOKEN", "Token invalido o vencido.");
            return;
        }

        // 3b. U3: usar los datos ACTUALES de la base, no los guardados en el token.
        //     Asi desactivar una cuenta o quitar un rol tiene efecto en el siguiente pedido.
        AuthenticatedUser user = authService.findById(validTokenUser.getId());
        if (user == null) {
            abort(request, Response.Status.UNAUTHORIZED, "INVALID_TOKEN", "Token invalido o vencido.");
            return;
        }
        if (!user.isActive()) {
            abort(request, Response.Status.UNAUTHORIZED, "ACCOUNT_DISABLED",
                    "Tu cuenta fue desactivada. Contactate con un administrador.");
            return;
        }

        // 4. Guardar "quien es" para el resto del pedido
        boolean secure = request.getSecurityContext() != null && request.getSecurityContext().isSecure();
        request.setSecurityContext(new TokenSecurityContext(user, secure));

        // 5. ¿Tiene el rol que pide el endpoint?
        String[] allowedRoles = allowedRoles(method, resourceClass);
        if (allowedRoles != null && Arrays.stream(allowedRoles).noneMatch(user::hasRole)) {
            abort(request, Response.Status.FORBIDDEN, "FORBIDDEN", "No tenes permiso para esta operacion.");
        }
    }

    private boolean isPublic(Method method, Class<?> resourceClass) {
        if (method.isAnnotationPresent(PermitAll.class)) {
            return true;
        }
        return !method.isAnnotationPresent(RolesAllowed.class)
                && resourceClass.isAnnotationPresent(PermitAll.class);
    }

    private String[] allowedRoles(Method method, Class<?> resourceClass) {
        RolesAllowed rolesAllowed = method.getAnnotation(RolesAllowed.class);
        if (rolesAllowed == null) {
            rolesAllowed = resourceClass.getAnnotation(RolesAllowed.class);
        }
        return rolesAllowed == null ? null : rolesAllowed.value();
    }

    private void abort(ContainerRequestContext request, Response.Status status, String error, String message) {
        request.abortWith(Response.status(status)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("authenticated", false, "error", error, "message", message))
                .build());
    }
}
