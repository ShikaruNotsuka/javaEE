package uy.cargauy.common;

import jakarta.ejb.Local;
import uy.cargauy.common.dto.AuthorityDashboardDto;

@Local
public interface AuthorityDashboardService {
    AuthorityDashboardDto getDashboard(AuthenticatedUser user);
}
