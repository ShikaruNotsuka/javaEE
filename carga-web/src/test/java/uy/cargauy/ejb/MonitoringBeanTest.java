package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.*;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uy.cargauy.common.AccessDeniedException;
import uy.cargauy.common.AuthenticatedUser;
import uy.cargauy.common.Roles;
import uy.cargauy.common.ServiceException;

class MonitoringBeanTest {
    private static final AuthenticatedUser OFFICIAL = user(Roles.OFFICIAL);
    private final MonitoringBean bean = new MonitoringBean();
    private final Map<String, Object> parameters = new HashMap<>();
    private final List<String> queries = new ArrayList<>();
    private List<Object[]> trips;
    private int first;
    private int limit;
    private final OffsetDateTime at = OffsetDateTime.parse("2026-11-12T08:00:00-03:00");

    @BeforeEach
    void setUp() throws Exception {
        trips = Collections.singletonList(new Object[] { 31L, "IN_PROGRESS", 2L, "Company B", "210000000020", false,
                5L, "TEST 5", 7L, "Origin", "Destination", "Grains", new BigDecimal("12.50"), at, at, null });
        var field = MonitoringBean.class.getDeclaredField("entityManager");
        field.setAccessible(true); field.set(bean, database());
    }

    @Test
    void ejbRejectsEveryNonOfficialBeforeQuerying() {
        for (String role : List.of(Roles.RESPONSIBLE, Roles.DRIVER, Roles.AUTHORITY, Roles.ADMINISTRATOR, "")) {
            assertThrows(AccessDeniedException.class, () -> bean.list(user(role), null, null, null, null, null, null));
            assertThrows(AccessDeniedException.class, () -> bean.detail(user(role), 31L));
        }
        assertThrows(AccessDeniedException.class, () -> bean.detail(null, 31L));
        assertTrue(queries.isEmpty());
    }

    @Test
    void paginatedProjectionUsesTwoQueriesRegardlessOfTheNumberOfTrips() {
        trips = Collections.nCopies(20, trips.getFirst());
        var result = bean.list(OFFICIAL, "IN_PROGRESS", "2", "2026-11-01", "2026-11-12", "3", "20");
        assertEquals(2, queries.size());
        assertEquals(60, first); assertEquals(20, limit);
        assertEquals(3, result.page()); assertEquals(100, result.total());
        assertEquals(20, result.items().size());
        var trip = result.items().getFirst();
        assertEquals(2L, trip.company().id()); assertFalse(trip.company().active());
        assertEquals("TEST 5", trip.vehicle().licensePlate());
        assertEquals("Origin", trip.guide().origin()); assertEquals(at.toString(), trip.startedAt());
        assertNull(trip.finishedAt());
        assertEquals(2L, parameters.get("companyId"));
        assertEquals("2026-11-01T00:00-03:00", parameters.get("from").toString());
        assertEquals("2026-11-13T00:00-03:00", parameters.get("to").toString());
    }

    @Test
    void defaultsAndEmptyPagesRetainPaginationMetadata() {
        trips = List.of();
        var result = bean.list(OFFICIAL, "", "", "", "", null, null);
        assertEquals(0, result.page()); assertEquals(20, result.size());
        assertTrue(result.items().isEmpty()); assertTrue(parameters.isEmpty());
    }

    @Test
    void invalidFiltersNeverReachTheDatabase() {
        for (String[] values : List.of(
                new String[] { "INVALID", null, null, null, null, null },
                new String[] { null, "0", null, null, null, null },
                new String[] { null, "1 or 1=1", null, null, null, null },
                new String[] { null, null, "2026-02-30", null, null, null },
                new String[] { null, null, "2026-11-12", "2026-11-11", null, null },
                new String[] { null, null, null, "9999-12-31", null, null },
                new String[] { null, null, null, null, "-1", null },
                new String[] { null, null, null, null, "2147483647", "100" },
                new String[] { null, null, null, null, null, "0" },
                new String[] { null, null, null, null, null, "101" })) {
            assertThrows(ServiceException.class, () -> bean.list(OFFICIAL, values[0], values[1], values[2], values[3], values[4], values[5]));
        }
        assertTrue(queries.isEmpty());
    }

    @Test
    void detailProjectsAllCollectionsAndLimitsLastPositionInSql() {
        var detail = bean.detail(OFFICIAL, 31L);
        assertEquals(5, queries.size());
        assertEquals(1, detail.events().size()); assertEquals("TRIP_START", detail.events().getFirst().type());
        assertEquals(new BigDecimal("50000"), detail.weighings().getFirst().recordedWeight());
        assertEquals(101L, detail.lastPosition().nodeId());
        assertEquals("DETECTED", detail.cases().getFirst().status());
        assertEquals(1, limit);
    }

    @Test
    void missingTripIs404AndInvalidTripIdsAre400() {
        trips = List.of();
        var failure = assertThrows(ServiceException.class, () -> bean.detail(OFFICIAL, 999L));
        assertEquals(ServiceException.Type.NOT_FOUND, failure.getType());
        assertEquals(1, queries.size());
        assertThrows(ServiceException.class, () -> bean.detail(OFFICIAL, null));
        assertThrows(ServiceException.class, () -> bean.detail(OFFICIAL, 0L));
    }

    private static AuthenticatedUser user(String role) {
        return new AuthenticatedUser(1L, "12345678", "test@example.invalid", true, List.of(role), null);
    }

    private EntityManager database() {
        return (EntityManager) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { EntityManager.class }, (proxy, method, args) -> {
            if (!method.getName().equals("createNativeQuery")) throw new UnsupportedOperationException(method.getName());
            String sql = (String) args[0]; queries.add(sql);
            return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] { Query.class }, (query, operation, values) -> switch (operation.getName()) {
                case "setParameter" -> { parameters.put((String) values[0], values[1]); yield query; }
                case "setFirstResult" -> { first = (Integer) values[0]; yield query; }
                case "setMaxResults" -> { limit = (Integer) values[0]; yield query; }
                case "getSingleResult" -> 100L;
                case "getResultList" -> {
                    if (sql.contains("with trip_state")) yield trips;
                    if (sql.contains("from trip_event")) yield Collections.singletonList(new Object[] { "event-1", "TRIP_START", at, null, "Started", null });
                    if (sql.contains("from weighing")) yield Collections.singletonList(new Object[] { 1L, 102L, "Scale", "Toll", new BigDecimal("50000"), at });
                    if (sql.contains("from tracking_position")) yield Collections.singletonList(new Object[] { 1L, 101L, "GPS", -34.8, -56.1, at });
                    if (sql.contains("from inspection_case")) yield Collections.singletonList(new Object[] { 1L, "EXCESS_WEIGHT", "DETECTED", "Evidence", at, null });
                    throw new UnsupportedOperationException(sql);
                }
                default -> throw new UnsupportedOperationException(operation.getName());
            });
        });
    }
}
