package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.time.OffsetDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import uy.cargauy.common.AccessDeniedException;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.InspectionVehicleDto;
import uy.cargauy.entity.Vehicle;

class InspectionVehicleBeanTest {

    private EntityManager entityManager;
    private TypedQuery<Object[]> query;
    private InspectionVehicleBean bean;

    @BeforeEach
    void setUp() {
        entityManager = mock(EntityManager.class);
        query = mock(TypedQuery.class);
        when(entityManager.createQuery(anyString(), eq(Object[].class))).thenReturn(query);
        when(query.setParameter(anyString(), nullable(Object.class))).thenReturn(query);
        bean = new InspectionVehicleBean(entityManager);
    }

    @ParameterizedTest
    @CsvSource({
        "company:desc, c.legalName DESC",
        "plate:asc, v.licensePlate ASC",
        "permitStart:desc, v.permitStartAt DESC",
        "permitEnd:asc, v.permitExpirationAt ASC",
        "status:asc, CASE WHEN v.permitStartAt > :todayStart THEN 0 WHEN v.permitExpirationAt < :todayStart THEN 2 ELSE 1 END ASC",
        "itv:desc, CASE WHEN v.itvExpirationAt >= :todayStart THEN 0 ELSE 1 END DESC",
        "openCases:desc, (SELECT COUNT(ic) FROM InspectionCase ic WHERE ic.vehicle = v AND ic.status IN :openStatuses) DESC"
    })
    @DisplayName("Cada criterio de fiscalización se aplica en el ORDER BY JPQL")
    void ordersInJpql(String sort, String expectedOrder) {
        when(query.getResultList()).thenReturn(List.of());

        bean.listVehicles(official(), null, sort);

        verify(entityManager).createQuery(org.mockito.ArgumentMatchers.contains(expectedOrder), eq(Object[].class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "company:asc", "plate:asc", "permitStart:desc", "permitEnd:asc", "openCases:desc",
            "status:asc", "itv:desc"})
    @DisplayName("todayStart se carga solo si el orden lo usa (Hibernate rechaza parámetros que la consulta no tiene)")
    void todayStartOnlyWhenUsed(String sort) {
        when(query.getResultList()).thenReturn(List.of());
        ArgumentCaptor<String> jpql = ArgumentCaptor.forClass(String.class);

        bean.listVehicles(official(), null, sort.isEmpty() ? null : sort);

        verify(entityManager).createQuery(jpql.capture(), eq(Object[].class));
        verify(query, times(jpql.getValue().contains(":todayStart") ? 1 : 0))
                .setParameter(eq("todayStart"), any());
    }

    @Test
    @DisplayName("Devuelve vigencia de permiso, ITV y casos abiertos")
    void mapsVehiclePermitAndInspectionState() {
        Vehicle vehicle = new Vehicle();
        vehicle.setId(9L);
        vehicle.setCompanyId(4L);
        vehicle.setLicensePlate("FISC 0901");
        vehicle.setPermitStartAt(OffsetDateTime.parse("2026-01-01T00:00:00-03:00"));
        vehicle.setPermitExpirationAt(OffsetDateTime.parse("2027-01-01T00:00:00-03:00"));
        vehicle.setItvExpirationAt(OffsetDateTime.parse("2025-10-15T00:00:00-03:00"));
        when(query.getResultList()).thenReturn(List.<Object[]>of(new Object[] {vehicle, "Transportes Demo", 2L}));

        List<InspectionVehicleDto> result = bean.listVehicles(official(), 4L, "permitEnd:asc");

        assertEquals(1, result.size());
        assertEquals("Transportes Demo", result.get(0).getCompanyName());
        assertEquals("FISC 0901", result.get(0).getLicensePlate());
        assertEquals("PERMIT_VALID", result.get(0).getVehicleStatus());
        assertEquals("2025-10-15", result.get(0).getItvExpiresOn());
        assertEquals(false, result.get(0).isItvValid());
        assertEquals(2L, result.get(0).getOpenCaseCount());
        verify(query).setParameter("companyId", 4L);
    }

    @Test
    @DisplayName("El EJB limita la consulta a OFFICIAL")
    void rejectsNonOfficialCaller() {
        AuthenticatedUser responsible = new AuthenticatedUser(
                2L, "12345678", "responsible@example.uy", true, List.of(Roles.RESPONSIBLE), 4L);

        assertThrows(AccessDeniedException.class, () -> bean.listVehicles(responsible, null, null));

        verify(entityManager, never()).createQuery(anyString(), eq(Object[].class));
    }

    @Test
    @DisplayName("Rechaza un criterio de orden que no forma parte del contrato")
    void rejectsUnknownSort() {
        assertThrows(ServiceException.class, () -> bean.listVehicles(official(), null, "company;drop"));
        verify(entityManager, never()).createQuery(anyString(), eq(Object[].class));
    }

    private static AuthenticatedUser official() {
        return new AuthenticatedUser(
                1L, "12345678", "official@example.uy", true, List.of(Roles.OFFICIAL), null);
    }
}
