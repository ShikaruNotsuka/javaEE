package uy.cargauy.common;

import java.util.Arrays;
import java.util.Objects;

public final class AccessControl {

    private AccessControl() {
    }

    // Exige que el usuario tenga al menos uno de los roles indicados.
    public static void requireRole(AuthenticatedUser user, String... roles) {
        if (user == null) {
            throw new AccessDeniedException("Usuario no autenticado.");
        }
        if (Arrays.stream(roles).noneMatch(user::hasRole)) {
            throw new AccessDeniedException("No tenes permiso para esta operacion.");
        }
    }

    // Exige que el usuario pertenezca a una empresa y devuelve su id.
    public static Long requireCompany(AuthenticatedUser user) {
        if (user == null || user.getCompanyId() == null) {
            throw new AccessDeniedException("El usuario no pertenece a ninguna empresa.");
        }
        return user.getCompanyId();
    }

    // Exige que un dato (vehiculo, chofer, viaje...) sea de la misma empresa que el usuario.
    public static void requireSameCompany(AuthenticatedUser user, Long companyIdOfResource) {
        Long userCompanyId = requireCompany(user);
        if (!Objects.equals(userCompanyId, companyIdOfResource)) {
            throw new AccessDeniedException("El recurso pertenece a otra empresa.");
        }
    }
}