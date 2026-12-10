package uy.cargauy.web;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.EJB;
import jakarta.enterprise.context.Dependent;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.SecurityContext;
import uy.cargauy.common.AuthorityDashboardService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.dto.AuthorityDashboardDto;
import uy.cargauy.common.dto.AuthorityDashboardDto.CargoByIndustry;
import uy.cargauy.common.dto.AuthorityDashboardDto.InfractionsByType;
import uy.cargauy.common.dto.AuthorityDashboardDto.TripsByMonth;
import uy.cargauy.web.security.CurrentUser;

@Path("/authority/dashboard")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed(Roles.AUTHORITY)
@Dependent
public class AuthorityDashboardResource {

    @EJB
    private AuthorityDashboardService dashboardService;

    @GET
    public AuthorityDashboardDto getDashboard(@Context SecurityContext securityContext) {
        return dashboardService.getDashboard(CurrentUser.from(securityContext));
    }

    @GET
    @Path("/export.csv")
    @Produces("text/csv; charset=utf-8")
    public Response exportCsv(@Context SecurityContext securityContext) {
        AuthorityDashboardDto dashboard = dashboardService.getDashboard(CurrentUser.from(securityContext));
        String csv = toCsv(dashboard);
        return Response.ok(csv.getBytes(StandardCharsets.UTF_8))
                .type("text/csv; charset=utf-8")
                .header("Content-Disposition", "attachment; filename=\"dashboard-autoridad.csv\"")
                .build();
    }

    private String toCsv(AuthorityDashboardDto dashboard) {
        StringBuilder csv = new StringBuilder("indicador,periodo,valor,confirmadas\n");
        append(csv, "empresas_habilitadas", "", dashboard.getEnabledCompanies(), "");
        append(csv, "vehiculos_habilitados", "", dashboard.getEnabledVehicles(), "");
        append(csv, "infracciones_detectadas", "", dashboard.getTotalDetected(), "");
        append(csv, "infracciones_confirmadas", "", dashboard.getTotalConfirmed(), "");
        append(csv, "tasa_confirmacion", "", dashboard.getConfirmationRate(), "");
        for (TripsByMonth trip : dashboard.getTripsByMonth()) {
            append(csv, "viajes", trip.getPeriod(), trip.getTrips(), "");
        }
        for (CargoByIndustry cargo : dashboard.getCargoByIndustry()) {
            append(csv, "volumen_por_rubro", cargo.getIndustry(), cargo.getVolume(), "");
        }
        for (InfractionsByType infraction : dashboard.getInfractionsByType()) {
            append(csv, "infracciones_por_tipo", infraction.getType(),
                    infraction.getDetected(), infraction.getConfirmed());
        }
        return csv.toString();
    }

    private void append(StringBuilder csv, String metric, String label, Object value, Object confirmed) {
        csv.append(cell(metric)).append(',')
                .append(cell(label)).append(',')
                .append(cell(value)).append(',')
                .append(cell(confirmed)).append('\n');
    }

    private String cell(Object value) {
        String text = value == null ? "" : value.toString();
        if (value instanceof BigDecimal) {
            text = ((BigDecimal) value).toPlainString();
        }
        if (!text.isEmpty() && "=+-@".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }
}
