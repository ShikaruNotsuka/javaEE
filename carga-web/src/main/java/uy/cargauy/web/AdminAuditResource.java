package uy.cargauy.web;

import java.util.List;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.Dependent;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.SecurityContext;
import uy.cargauy.common.AdminUserService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.dto.AuditLogDto;
import uy.cargauy.web.security.CurrentUser;

@Path("/admin/auditoria")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed(Roles.ADMINISTRATOR)
@Dependent
public class AdminAuditResource {

    @EJB
    private AdminUserService adminUserService;

    /** GET /api/admin/auditoria?action=&entityType=&q= → 200 con la lista de eventos de auditoria */
    @GET
    public List<AuditLogDto> listAuditLogs(@QueryParam("action") String action,
                                           @QueryParam("entityType") String entityType,
                                           @QueryParam("q") String query,
                                           @Context SecurityContext securityContext) {
        return adminUserService.listAuditLogs(CurrentUser.from(securityContext), action, entityType, query);
    }
}
