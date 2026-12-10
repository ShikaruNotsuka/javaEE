package uy.cargauy.web.rest;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import java.util.List;
import java.util.Map;

import uy.cargauy.ejb.NodeManagementBean;
import uy.cargauy.ejb.dto.NodeCreateDto;
import uy.cargauy.ejb.dto.NodeResponseDto;
import uy.cargauy.ejb.dto.NodeUpdateDto;

@Path("/admin/nodos")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed("ADMINISTRATOR")
public class NodeAdminResource {

    @EJB
    private NodeManagementBean nodeManagementBean;

    @Context
    private SecurityContext securityContext;

    @GET
    public Response listNodes() {
        List<NodeResponseDto> nodes = nodeManagementBean.findAllNodes();
        return Response.ok(nodes).build();
    }

    @GET
    @Path("/active-trips")
    public Response listActiveTrips() {
        return Response.ok(nodeManagementBean.findActiveTripsForNodesView()).build();
    }

    @GET
    @Path("/{id}")
    public Response getNode(@PathParam("id") Long id) {
        NodeResponseDto node = nodeManagementBean.findNodeById(id);
        if (node == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        return Response.ok(node).build();
    }

    @POST
    public Response createNode(NodeCreateDto dto) {
        String adminUser = getPrincipalName();
        // Devuelve la credencial en texto plano SOLAMENTE en esta respuesta (por única vez)
        NodeResponseDto created = nodeManagementBean.createNode(dto, adminUser);
        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    @PUT
    @Path("/{id}")
    public Response updateNode(@PathParam("id") Long id, NodeUpdateDto dto) {
        String adminUser = getPrincipalName();
        NodeResponseDto updated = nodeManagementBean.updateNode(id, dto, adminUser);
        if (updated == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        return Response.ok(updated).build();
    }

    @PUT
    @Path("/{id}/activate")
    public Response activateNode(@PathParam("id") Long id) {
        String adminUser = getPrincipalName();
        boolean success = nodeManagementBean.setNodeActiveStatus(id, true, adminUser);
        if (!success) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        return Response.noContent().build();
    }

    @PUT
    @Path("/{id}/deactivate")
    public Response deactivateNode(@PathParam("id") Long id) {
        String adminUser = getPrincipalName();
        boolean success = nodeManagementBean.setNodeActiveStatus(id, false, adminUser);
        if (!success) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        return Response.noContent().build();
    }

    @POST
    @Path("/{id}/rotate-credential")
    public Response rotateCredential(@PathParam("id") Long id) {
        String adminUser = getPrincipalName();
        // Genera nueva credencial y la retorna en texto plano solo por esta única vez
        NodeResponseDto rotated = nodeManagementBean.rotateCredential(id, adminUser);
        if (rotated == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        return Response.ok(rotated).build();
    }

    @PUT
    @Path("/{id}/estado")
    public Response setNodeState(@PathParam("id") Long id, Map<String, Object> body) {
        String adminUser = getPrincipalName();
        boolean active = body != null && Boolean.TRUE.equals(body.get("active"));
        boolean success = nodeManagementBean.setNodeActiveStatus(id, active, adminUser);
        if (!success) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }
        return Response.ok(nodeManagementBean.findNodeById(id)).build();
    }

    @POST
    @Path("/{id}/credencial")
    public Response rotateCredentialAlias(@PathParam("id") Long id) {
        return rotateCredential(id);
    }

    private String getPrincipalName() {
        if (securityContext != null && securityContext.getUserPrincipal() != null) {
            return securityContext.getUserPrincipal().getName();
        }
        return "admin";
    }
}
