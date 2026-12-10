package uy.cargauy.web;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.Dependent;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import uy.cargauy.common.InspectionCaseService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.dto.CompanyApplicationCreateDto;
import uy.cargauy.common.dto.CompanyApplicationDto;
import uy.cargauy.common.dto.CompanyApplicationReviewDto;
import uy.cargauy.common.dto.CompanyCreateDto;
import uy.cargauy.common.dto.CompanyDeactivateDto;
import uy.cargauy.common.dto.CompanyUpdateDto;
import uy.cargauy.common.dto.InspectionCaseDto;
import uy.cargauy.common.dto.DriverLinkDto;
import uy.cargauy.ejb.CompanyBean;
import uy.cargauy.web.security.CurrentUser;

import java.util.List;
import java.util.Map;

@Path("/company-applications")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@Dependent
public class CompanyApplicationResource {

    @Inject
    private CompanyBean companyBean;

    @EJB
    private InspectionCaseService inspectionCaseService;

    // Cualquier usuario autenticado (sin empresa) puede pedir una.
    @POST
    public Response createApplication(CompanyApplicationCreateDto dto, @Context SecurityContext securityContext) {
        CompanyApplicationDto created = companyBean.createApplication(CurrentUser.from(securityContext), dto);
        return Response.status(Response.Status.CREATED).entity(created).build();
    }

    @GET
    @Path("/mine")
    public Response listMyApplications(@Context SecurityContext securityContext) {
        List<CompanyApplicationDto> applications = companyBean.listMyApplications(CurrentUser.from(securityContext));
        return Response.ok(applications).build();
    }

    @GET
    @RolesAllowed(Roles.OFFICIAL)
    public Response listApplications(@QueryParam("status") String status, @Context SecurityContext securityContext) {
        List<CompanyApplicationDto> applications = companyBean.listApplications(CurrentUser.from(securityContext), status);
        return Response.ok(applications).build();
    }

    @GET
    @Path("/companies")
    @RolesAllowed(Roles.OFFICIAL)
    public Response listCompanies(@Context SecurityContext securityContext) {
        List<Map<String, Object>> companies = companyBean.listCompanies(CurrentUser.from(securityContext));
        return Response.ok(companies).build();
    }

    // ==========================================
    // CU-20: GESTIÓN DE EMPRESAS (funcionario)
    // ==========================================

    @POST
    @Path("/companies")
    @RolesAllowed(Roles.OFFICIAL)
    public Response createCompany(CompanyCreateDto dto, @Context SecurityContext securityContext) {
        Long id = companyBean.createCompany(CurrentUser.from(securityContext), dto);
        return Response.status(Response.Status.CREATED).entity(Map.of("id", id)).build();
    }

    @PUT
    @Path("/companies/{id}")
    @RolesAllowed(Roles.OFFICIAL)
    public Response updateCompany(@PathParam("id") Long id, CompanyUpdateDto dto, @Context SecurityContext securityContext) {
        companyBean.updateCompany(CurrentUser.from(securityContext), id, dto);
        return Response.status(Response.Status.NO_CONTENT).build();
    }

    @POST
    @Path("/companies/{id}/deactivate")
    @RolesAllowed(Roles.OFFICIAL)
    public Response deactivateCompany(@PathParam("id") Long id, CompanyDeactivateDto dto, @Context SecurityContext securityContext) {
        companyBean.deactivateCompany(CurrentUser.from(securityContext), id, dto == null ? null : dto.getReason());
        return Response.status(Response.Status.NO_CONTENT).build();
    }

    @GET
    @Path("/companies/{id}/inspection-cases")
    @RolesAllowed(Roles.OFFICIAL)
    public Response listCompanyInspectionCases(@PathParam("id") Long id, @Context SecurityContext securityContext) {
        companyBean.requireCompanyExists(CurrentUser.from(securityContext), id);
        List<InspectionCaseDto> cases = inspectionCaseService.listCasesForCompany(CurrentUser.from(securityContext), id);
        return Response.ok(cases).build();
    }

    @PUT
    @Path("/{id}/review")
    @RolesAllowed(Roles.OFFICIAL)
    public Response reviewApplication(@PathParam("id") Long id, CompanyApplicationReviewDto reviewDto, @Context SecurityContext securityContext) {
        CompanyApplicationDto updated = companyBean.reviewApplication(CurrentUser.from(securityContext), id, reviewDto);
        return Response.ok(updated).build();
    }

    // ==========================================
    // U5 & U6: GESTIÓN DE CHOFERES DE EMPRESA
    // ==========================================

    @POST
    @Path("/drivers/link")
    @RolesAllowed(Roles.RESPONSIBLE)
    public Response linkDriver(DriverLinkDto dto, @Context SecurityContext securityContext) {
        companyBean.linkDriverToCompany(CurrentUser.from(securityContext), dto == null ? null : dto.getDocument());
        return Response.status(Response.Status.NO_CONTENT).build();
    }

    @DELETE
    @Path("/drivers/{driverId}")
    @RolesAllowed(Roles.RESPONSIBLE)
    public Response unlinkDriver(@PathParam("driverId") Long driverId, @Context SecurityContext securityContext) {
        companyBean.unlinkDriverFromCompany(CurrentUser.from(securityContext), driverId);
        return Response.status(Response.Status.NO_CONTENT).build();
    }
}
