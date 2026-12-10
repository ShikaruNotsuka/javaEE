package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;

import uy.cargauy.common.AccessDeniedException;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;

class AuthorityDashboardBeanTest {

    @Test
    void rejectsUsersWithoutAuthorityRoleBeforeQuerying() {
        AuthorityDashboardBean bean = new AuthorityDashboardBean();
        AuthenticatedUser responsible = new AuthenticatedUser(
                1L, "12345678", "responsable@example.invalid", true,
                List.of(Roles.RESPONSIBLE), null
        );

        assertThrows(AccessDeniedException.class, () -> bean.getDashboard(responsible));
    }

    @Test
    void rejectsMissingUserBeforeQuerying() {
        AuthorityDashboardBean bean = new AuthorityDashboardBean();

        assertThrows(AccessDeniedException.class, () -> bean.getDashboard(null));
    }
}
