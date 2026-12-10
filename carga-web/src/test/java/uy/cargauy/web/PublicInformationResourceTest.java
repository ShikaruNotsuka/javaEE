package uy.cargauy.web;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.beans.Introspector;
import java.lang.reflect.Proxy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uy.cargauy.common.ServiceException;
import uy.cargauy.common.dto.PublicPermitDto;
import uy.cargauy.common.dto.PublicStatisticsDto;
import uy.cargauy.ejb.PublicInformationBean;
import uy.cargauy.web.security.ServiceExceptionMapper;

/** Endpoint policy tests; native SQL and JSON are exercised by test-public-api.ps1. */
class PublicInformationResourceTest {
    private PublicInformationBean bean;
    private PublicInformationResource resource;
    private List<?> permitRows;
    private long companyCount;
    private Object[] vehicleCounts;
    private List<?> tripRows;
    private final Map<String, Object> parameters = new HashMap<>();

    @BeforeEach
    void setUp() throws Exception {
        bean = new PublicInformationBean();
        set(bean, "clock", Clock.fixed(Instant.parse("2026-11-06T02:30:00Z"), ZoneId.of("America/Montevideo")));
        set(bean, "entityManager", database());
        permitRows = Collections.singletonList(new Object[] { true, 2L, 0L, 0L });
        companyCount = 5;
        vehicleCounts = new Object[] { 12L, 5L };
        tripRows = List.of();
        resource = new PublicInformationResource();
        set(resource, "publicInformation", bean);
    }

    @Test
    void permitsExposeOnlyTheRequestedState() throws Exception {
        var response = resource.permits(" 210000000019 ");
        assertEquals(200, response.getStatus());
        assertEquals("no-store", response.getHeaderString("Cache-Control"));
        var dto = (PublicPermitDto) response.getEntity();
        assertTrue(dto.isEnabled());
        assertEquals("VALID", dto.getPermitsStatus());
        assertEquals("210000000019", parameters.get("registrationNumber"));
        assertEquals(Set.of("enabled", "permitsStatus"), properties(PublicPermitDto.class));
        // In Uruguay it is still November 5. Expiration dates include the whole local day.
        assertEquals("2026-11-05T00:00-03:00", parameters.get("today").toString());
        assertEquals("2026-11-06T00:00-03:00", parameters.get("tomorrow").toString());
    }

    @Test
    void expiredPermitsTakePrecedenceOverCurrentOrFuturePermits() {
        permitRows = Collections.singletonList(new Object[] { true, 3L, 1L, 1L });
        var dto = (PublicPermitDto) resource.permits("210000000019").getEntity();
        assertTrue(dto.isEnabled());
        assertEquals("EXPIRED", dto.getPermitsStatus());
    }

    @Test
    void inactiveNoPermitsAndFuturePermitsRemainDistinct() {
        for (Object[] example : List.of(
                new Object[] { false, 1L, 0L, 0L, "VALID" },
                new Object[] { true, 0L, 0L, 0L, "NO_PERMITS" },
                new Object[] { true, 2L, 0L, 1L, "NOT_YET_VALID" })) {
            permitRows = Collections.singletonList(Arrays.copyOf(example, 4));
            var dto = (PublicPermitDto) resource.permits("210000000019").getEntity();
            assertEquals(example[0], dto.isEnabled());
            assertEquals(example[4], dto.getPermitsStatus());
        }
    }

    @Test
    void unknownCompanyReturnsClear404() {
        permitRows = List.of();
        var failure = assertThrows(ServiceException.class, () -> resource.permits("999999999999"));
        assertEquals("COMPANY_NOT_FOUND", failure.getCode());
        assertEquals(404, new ServiceExceptionMapper().toResponse(failure).getStatus());
    }

    @Test
    void malformedRegistrationNumbersAre400BeforeQuerying() throws Exception {
        set(bean, "entityManager", null);
        for (String number : Arrays.asList(null, "", " ", "123", "2100000000190", "21000000001x", "' or 1=1 --")) {
            var failure = assertThrows(ServiceException.class, () -> resource.permits(number));
            assertEquals("INVALID_REGISTRATION_NUMBER", failure.getCode());
            assertEquals(400, new ServiceExceptionMapper().toResponse(failure).getStatus());
        }
    }

    @Test
    void nationalCountsRequireFiveContributingCompanies() {
        for (long companies : List.of(0L, 1L, 4L, 5L, 6L)) {
            companyCount = companies;
            vehicleCounts = new Object[] { 1000L, companies };
            var dto = statistics(null);
            assertEquals(companies < 5, dto.getEnabledCompanies().isSuppressed());
            assertEquals(companies < 5 ? null : companies, dto.getEnabledCompanies().getCount());
            assertEquals(companies < 5, dto.getEnabledVehicles().isSuppressed());
            assertEquals(companies < 5 ? null : 1000L, dto.getEnabledVehicles().getCount());
        }
    }

    @Test
    void vehicleContributorsAreIndependentOfTotalEnabledCompanies() {
        companyCount = 50;
        vehicleCounts = new Object[] { 1000L, 4L };
        var dto = statistics(null);
        assertFalse(dto.getEnabledCompanies().isSuppressed());
        assertTrue(dto.getEnabledVehicles().isSuppressed());
        assertNull(dto.getEnabledVehicles().getCount());
    }

    @Test
    void monthlyTripsRequireCompaniesVehiclesAndDrivers() {
        tripRows = List.of(
                new Object[] { 1, 80L, 4L, 8L, 8L },
                new Object[] { 2, 80L, 5L, 4L, 8L },
                new Object[] { 3, 80L, 5L, 8L, 4L },
                new Object[] { 4, 80L, 5L, 5L, 5L });
        var months = statistics("2026").getCompletedTrips();
        for (int i = 0; i < 3; i++) {
            assertTrue(months.get(i).isSuppressed());
            assertNull(months.get(i).getCount());
        }
        assertFalse(months.get(3).isSuppressed());
        assertEquals(80L, months.get(3).getCount());
        assertEquals("2026-04", months.get(3).getPeriod());
        assertTrue(months.get(4).isSuppressed()); // empty months reveal no zero
        assertNull(months.get(4).getCount());
    }

    @Test
    void periodsAreFixedClosedMonthsInUruguay() throws Exception {
        var dto = statistics(null);
        assertEquals("2026-11-05", dto.getSnapshotDate());
        assertEquals(2026, dto.getYear());
        assertEquals(10, dto.getCompletedTrips().size());
        assertEquals("2026-10", dto.getCompletedTrips().getLast().getPeriod());
        assertEquals("2026-11-01T00:00-03:00", parameters.get("end").toString());
        assertEquals(12, statistics("2025").getCompletedTrips().size());
        assertEquals("2026-01-01T00:00-03:00", parameters.get("end").toString());
        set(bean, "clock", Clock.fixed(Instant.parse("2026-01-10T12:00:00Z"), ZoneId.of("America/Montevideo")));
        assertTrue(statistics(null).getCompletedTrips().isEmpty());
    }

    @Test
    void invalidYearsCannotCreateCustomOrFuturePeriods() throws Exception {
        set(bean, "entityManager", null);
        for (String year : List.of("", "1999", "2027", "2026-01", "2026.0", "all", "2026 or 1=1")) {
            var failure = assertThrows(ServiceException.class, () -> resource.statistics(year));
            assertEquals("INVALID_YEAR", failure.getCode());
            assertEquals(400, new ServiceExceptionMapper().toResponse(failure).getStatus());
        }
    }

    @Test
    void statisticsExposeOnlyAggregateAllowlist() throws Exception {
        var response = resource.statistics(null);
        assertEquals(200, response.getStatus());
        assertEquals("no-store", response.getHeaderString("Cache-Control"));
        assertEquals(Set.of("minimumCompanyCount", "snapshotDate", "year", "enabledCompanies", "enabledVehicles", "completedTrips"),
                properties(PublicStatisticsDto.class));
        assertEquals(Set.of("count", "suppressed"), properties(PublicStatisticsDto.Aggregate.class));
        assertEquals(Set.of("period", "count", "suppressed"), properties(PublicStatisticsDto.MonthlyAggregate.class));
        assertEquals(5, ((PublicStatisticsDto) response.getEntity()).getMinimumCompanyCount());
    }

    private PublicStatisticsDto statistics(String year) {
        return (PublicStatisticsDto) resource.statistics(year).getEntity();
    }

    private static Set<String> properties(Class<?> type) throws Exception {
        return Arrays.stream(Introspector.getBeanInfo(type, Object.class).getPropertyDescriptors())
                .map(p -> p.getName()).collect(Collectors.toSet());
    }

    private static void set(Object object, String name, Object value) throws Exception {
        var field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(object, value);
    }

    private EntityManager database() {
        return (EntityManager) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { EntityManager.class },
                (proxy, method, args) -> {
                    if (!method.getName().equals("createNativeQuery")) throw new UnsupportedOperationException(method.getName());
                    String sql = (String) args[0];
                    return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Query.class },
                            (query, operation, values) -> switch (operation.getName()) {
                                case "setParameter" -> { parameters.put((String) values[0], values[1]); yield query; }
                                case "getSingleResult" -> sql.contains("count(*)") ? companyCount : vehicleCounts;
                                case "getResultList" -> sql.contains("registration_number") ? permitRows : tripRows;
                                default -> throw new UnsupportedOperationException(operation.getName());
                            });
                });
    }
}
