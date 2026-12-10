package uy.cargauy.web;

import java.util.List;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.Dependent;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import uy.cargauy.common.AdminUserService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.dto.AdminUserCreateDto;
import uy.cargauy.common.dto.AdminUserDto;
import uy.cargauy.common.dto.UserStatusDto;
import uy.cargauy.web.security.CurrentUser;

@Path("/admin/usuarios")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed(Roles.ADMINISTRATOR)
@Dependent
public class AdminUserResource {
	
    @EJB
    private AdminUserService adminUserService;

    /** GET /api/admin/usuarios?role=&active=&q= → 200 con la lista (o []) */
    @GET
    public List<AdminUserDto> list(@QueryParam("role") String role,
                                   @QueryParam("active") Boolean active,
                                   @QueryParam("q") String query,
                                   @Context SecurityContext securityContext) {
        return adminUserService.list(CurrentUser.from(securityContext), role, active, query);
    }
    /** GET /api/admin/usuarios/{id} → 200 */
    @GET
    @Path("/{id}")
    public AdminUserDto get(@PathParam("id") Long id, @Context SecurityContext securityContext) {
        return adminUserService.get(CurrentUser.from(securityContext), id);
    }
    
    /** POST /api/admin/usuarios → 201 con el usuario creado */
    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    public Response create(AdminUserCreateDto data, @Context SecurityContext securityContext) {
        AdminUserDto created = adminUserService.create(CurrentUser.from(securityContext), data);
        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    /** PUT /api/admin/usuarios/{id}/roles/{role} → 200 con el usuario */
    @PUT
    @Path("/{id}/roles/{role}")
    public AdminUserDto addRole(@PathParam("id") Long id, @PathParam("role") String role,
                                @Context SecurityContext securityContext) {
        return adminUserService.addRole(CurrentUser.from(securityContext), id, role);
    }

    /** DELETE /api/admin/usuarios/{id}/roles/{role} → 200 con el usuario */
    @DELETE
    @Path("/{id}/roles/{role}")
    public AdminUserDto removeRole(@PathParam("id") Long id, @PathParam("role") String role,
                                   @Context SecurityContext securityContext) {
        return adminUserService.removeRole(CurrentUser.from(securityContext), id, role);
    }

    /** PUT /api/admin/usuarios/{id}/estado  { "active": false } → 200 con el usuario */
    @PUT
    @Path("/{id}/estado")
    @Consumes(MediaType.APPLICATION_JSON)
    public AdminUserDto setActive(@PathParam("id") Long id, UserStatusDto body,
                                  @Context SecurityContext securityContext) {
        return adminUserService.setActive(CurrentUser.from(securityContext), id,
                body == null ? null : body.getActive());
    }
}
