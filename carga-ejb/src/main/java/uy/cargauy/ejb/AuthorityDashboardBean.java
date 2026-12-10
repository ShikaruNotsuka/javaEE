package uy.cargauy.ejb;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import uy.cargauy.common.AccessControl;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.AuthorityDashboardService;
import uy.cargauy.common.Roles;
import uy.cargauy.common.dto.AuthorityDashboardDto;
import uy.cargauy.common.dto.AuthorityDashboardDto.CargoByIndustry;
import uy.cargauy.common.dto.AuthorityDashboardDto.InfractionsByType;
import uy.cargauy.common.dto.AuthorityDashboardDto.TripsByMonth;

@Stateless
public class AuthorityDashboardBean implements AuthorityDashboardService {

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    @Override
    public AuthorityDashboardDto getDashboard(AuthenticatedUser user) {
        AccessControl.requireRole(user, Roles.AUTHORITY);

        AuthorityDashboardDto dashboard = new AuthorityDashboardDto();
        dashboard.setEnabledCompanies(scalar("""
                select count(*)
                from company
                where active = true
                """));
        dashboard.setEnabledVehicles(scalar("""
                select count(*)
                from vehicle v
                join company c on c.id = v.company_id
                where c.active = true
                  and v.permit_start_at <= now()
                  and v.permit_expiration_at >= now()
                  and v.itv_expiration_at >= now()
                """));
        dashboard.setTripsByMonth(tripsByMonth());
        dashboard.setCargoByIndustry(cargoByIndustry());
        dashboard.setInfractionsByType(infractionsByType());

        long detected = 0;
        long confirmed = 0;
        for (InfractionsByType infraction : dashboard.getInfractionsByType()) {
            detected += infraction.getDetected();
            confirmed += infraction.getConfirmed();
        }
        dashboard.setTotalDetected(detected);
        dashboard.setTotalConfirmed(confirmed);
        dashboard.setConfirmationRate(detected == 0 ? 0.0 : (double) confirmed / detected);
        return dashboard;
    }

    private long scalar(String sql) {
        return ((Number) entityManager.createNativeQuery(sql).getSingleResult()).longValue();
    }

    private List<TripsByMonth> tripsByMonth() {
        List<?> rows = entityManager.createNativeQuery("""
                select to_char(
                    date_trunc('month', g.guide_at at time zone 'America/Montevideo'),
                    'YYYY-MM'
                ), count(*)
                from trip t
                join guide g on g.id = t.guide_id
                where g.guide_at >= (
                    date_trunc('month', now() at time zone 'America/Montevideo')
                    - interval '11 months'
                ) at time zone 'America/Montevideo'
                  and g.guide_at < now()
                group by 1
                order by 1
                """).getResultList();

        List<TripsByMonth> result = new ArrayList<>();
        for (Object rowValue : rows) {
            Object[] row = (Object[]) rowValue;
            result.add(new TripsByMonth(row[0].toString(), ((Number) row[1]).longValue()));
        }
        return result;
    }

    private List<CargoByIndustry> cargoByIndustry() {
        List<?> rows = entityManager.createNativeQuery("""
                select g.client_industry, coalesce(sum(g.cargo_volume), 0)
                from trip t
                join guide g on g.id = t.guide_id
                where g.guide_at < now()
                group by g.client_industry
                order by g.client_industry
                """).getResultList();

        List<CargoByIndustry> result = new ArrayList<>();
        for (Object rowValue : rows) {
            Object[] row = (Object[]) rowValue;
            result.add(new CargoByIndustry(row[0].toString(), (BigDecimal) row[1]));
        }
        return result;
    }

    private List<InfractionsByType> infractionsByType() {
        List<?> rows = entityManager.createNativeQuery("""
                select case_type, count(*),
                       count(*) filter (where status = 'CONFIRMED')
                from inspection_case
                group by case_type
                order by case_type
                """).getResultList();

        List<InfractionsByType> result = new ArrayList<>();
        for (Object rowValue : rows) {
            Object[] row = (Object[]) rowValue;
            result.add(new InfractionsByType(
                    row[0].toString(),
                    ((Number) row[1]).longValue(),
                    ((Number) row[2]).longValue()
            ));
        }
        return result;
    }
}
