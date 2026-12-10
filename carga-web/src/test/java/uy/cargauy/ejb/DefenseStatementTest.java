package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.TypedQuery;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uy.cargauy.common.*;
import uy.cargauy.entity.*;

class DefenseStatementTest {
    EntityManager em;
    InspectionCaseBean bean;
    InspectionCase c;
    AuthenticatedUser owner = new AuthenticatedUser(10L, "1", "a@b", true, List.of(Roles.RESPONSIBLE), 1L);
    AuthenticatedUser other = new AuthenticatedUser(11L, "2", "c@d", true, List.of(Roles.RESPONSIBLE), 2L);
    AuthenticatedUser official = new AuthenticatedUser(12L, "3", "e@f", true, List.of(Roles.OFFICIAL), null);
    TypedQuery<DefenseStatement> defenses;
    TypedQuery<InspectionResolution> resolutions;
    TypedQuery<InspectionCaseAction> actions;

    @SuppressWarnings("unchecked")
    @BeforeEach void setup() {
        em = mock(EntityManager.class);
        bean = new InspectionCaseBean(em);
        c = new InspectionCase(); c.setId(5L); c.setStatus(InspectionCaseStatus.IN_RESPONSE_PERIOD);
        c.setDeadlineAt(OffsetDateTime.now().plusDays(1));
        Vehicle vehicle = new Vehicle(); vehicle.setId(4L); vehicle.setCompanyId(1L); c.setVehicle(vehicle);
        when(em.find(InspectionCase.class, 5L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(c);
        when(em.find(AppUser.class, 10L)).thenReturn(new AppUser());
        Company company = new Company(); company.setId(1L);
        when(em.find(Company.class, 1L)).thenReturn(company);
        defenses = mock(TypedQuery.class); resolutions = mock(TypedQuery.class); actions = mock(TypedQuery.class);
        when(em.createQuery(anyString(), eq(DefenseStatement.class))).thenReturn(defenses);
        when(em.createQuery(anyString(), eq(InspectionResolution.class))).thenReturn(resolutions);
        when(em.createQuery(anyString(), eq(InspectionCaseAction.class))).thenReturn(actions);
        when(defenses.setParameter(anyString(), any())).thenReturn(defenses); when(defenses.getResultList()).thenReturn(List.of());
        when(resolutions.setParameter(anyString(), any())).thenReturn(resolutions); when(resolutions.getResultList()).thenReturn(List.of());
        when(actions.setParameter(anyString(), any())).thenReturn(actions); when(actions.getResultList()).thenReturn(List.of());
    }
    @Test void ownCompanyCanSubmitAndAuditIsWritten() {
        var dto = bean.submitDefense(owner, 5L, "  mi descargo  ");
        assertEquals("mi descargo", dto.getDefenseContent());
        assertNotNull(dto.getDefenseSubmittedAt());
        verify(em).persist(argThat(x -> x instanceof DefenseStatement d && d.getContent().equals("mi descargo")));
        verify(em).persist(argThat(x -> x instanceof InspectionCaseAction a && a.getAction().equals("DEFENSE_SUBMITTED") && a.getPerformedByUser() != null));
    }
    @Test void roleAndCompanyAreEnforced() {
        assertThrows(AccessDeniedException.class, () -> bean.submitDefense(official, 5L, "test"));
        assertThrows(AccessDeniedException.class, () -> bean.submitDefense(other, 5L, "test"));
        verify(em, never()).persist(any());
    }
    @Test void rejectsEmptyLateAndDuplicate() {
        assertThrows(ServiceException.class, () -> bean.submitDefense(owner, 5L, "  "));
        c.setDeadlineAt(OffsetDateTime.now().minusSeconds(1));
        assertEquals("DEFENSE_PERIOD_CLOSED", assertThrows(ServiceException.class, () -> bean.submitDefense(owner, 5L, "test")).getCode());
        c.setDeadlineAt(OffsetDateTime.now().plusDays(1));
        when(defenses.getResultList()).thenReturn(List.of(new DefenseStatement()));
        assertEquals("DEFENSE_ALREADY_SUBMITTED", assertThrows(ServiceException.class, () -> bean.submitDefense(owner, 5L, "test")).getCode());
        verify(em, never()).persist(any());
    }
    @Test void confirmationWaitsForDefenseOrDeadline() {
        assertEquals("DEFENSE_PERIOD_OPEN", assertThrows(ServiceException.class, () -> bean.confirmCase(official, 5L, null)).getCode());
        verify(em, never()).persist(any());
    }
}
