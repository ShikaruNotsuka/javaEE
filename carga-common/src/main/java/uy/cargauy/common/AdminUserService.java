package uy.cargauy.common;

import java.util.List;

import jakarta.ejb.Local;
import uy.cargauy.common.dto.AdminUserCreateDto;
import uy.cargauy.common.dto.AdminUserDto;
import uy.cargauy.common.dto.AuditLogDto;

@Local
public interface AdminUserService {

    List<AdminUserDto> list(AuthenticatedUser admin, String role, Boolean active, String query);

    AdminUserDto get(AuthenticatedUser admin, Long userId);

    AdminUserDto create(AuthenticatedUser admin, AdminUserCreateDto data);

    AdminUserDto addRole(AuthenticatedUser admin, Long userId, String role);

    AdminUserDto removeRole(AuthenticatedUser admin, Long userId, String role);

    AdminUserDto setActive(AuthenticatedUser admin, Long userId, Boolean active);

    List<AuditLogDto> listAuditLogs(AuthenticatedUser admin, String action, String entityType, String query);
}
