package uy.cargauy.web;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

import jakarta.annotation.security.RolesAllowed;
import uy.cargauy.common.Roles;

class AuthorityDashboardResourceTest {

    @Test
    void dashboardEndpointsRequireAuthorityRole() throws NoSuchMethodException {
        RolesAllowed rolesAllowed = AuthorityDashboardResource.class.getAnnotation(RolesAllowed.class);

        assertNotNull(rolesAllowed);
        assertArrayEquals(new String[]{Roles.AUTHORITY}, rolesAllowed.value());
        assertNotNull(AuthorityDashboardResource.class.getMethod("getDashboard", jakarta.ws.rs.core.SecurityContext.class));
        assertNotNull(AuthorityDashboardResource.class.getMethod("exportCsv", jakarta.ws.rs.core.SecurityContext.class));
    }
}
