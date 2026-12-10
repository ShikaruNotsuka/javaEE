package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.SecurityContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uy.cargauy.common.AccessDeniedException;
import uy.cargauy.common.ServiceException;
import uy.cargauy.entity.Trip;
import uy.cargauy.entity.TripEvent;
import uy.cargauy.entity.Vehicle;
import uy.cargauy.web.TripResource;

class TripEventsTest {
    private static final Long RESPONSIBLE_USER_ID = 10L;
    private TripBean bean;
    private Trip trip;
    private Long membershipCompanyId;
    private long responsibleRoleCount;
    private List<TripEvent> events;
    private int eventQueries;

    @BeforeEach
    void setUp() throws Exception {
        membershipCompanyId = 1L;
        responsibleRoleCount = 1L;
        events = List.of();
        eventQueries = 0;
        Vehicle vehicle = new Vehicle();
        vehicle.setCompanyId(1L);
        trip = new Trip();
        trip.setId(7L);
        trip.setVehicle(vehicle);
        EntityManager manager = (EntityManager) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{EntityManager.class}, (proxy, method, args) -> {
                    if (method.getName().equals("find")) {
                        return trip;
                    }
                    if (method.getName().equals("createNativeQuery")) {
                        String sql = (String) args[0];
                        boolean isRoleQuery = sql.contains("app_user_role");
                        return nativeQuery(isRoleQuery);
                    }
                    if (method.getName().equals("createQuery")) {
                        eventQueries++;
                        return typedEventsQuery();
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        bean = new TripBean();
        var field = TripBean.class.getDeclaredField("entityManager");
        field.setAccessible(true);
        field.set(bean, manager);
    }

    @Test
    void routesMatchTheWebAndSupportBothEnglishAndSpanishAliases() throws Exception {
        assertEquals("/empresa", TripResource.class.getAnnotation(Path.class).value());
        assertEquals("/viajes/{id}/events", TripResource.class
                .getMethod("getTripEventsForCompany", Long.class, SecurityContext.class)
                .getAnnotation(Path.class).value());
        assertEquals("/viajes/{id}/eventos", TripResource.class
                .getMethod("getTripEvents", Long.class, SecurityContext.class)
                .getAnnotation(Path.class).value());
    }

    @Test
    void deniesUsersWithoutResponsibleRoleOrCompany() {
        responsibleRoleCount = 0L;
        assertThrows(AccessDeniedException.class,
                () -> bean.getTripEventsForCompanyResponsible(RESPONSIBLE_USER_ID, 7L));

        responsibleRoleCount = 1L;
        membershipCompanyId = null;
        assertThrows(AccessDeniedException.class,
                () -> bean.getTripEventsForCompanyResponsible(RESPONSIBLE_USER_ID, 7L));
        assertEquals(0, eventQueries);
    }

    @Test
    void deniesNullOrInvalidResponsibleUserId() {
        assertThrows(AccessDeniedException.class,
                () -> bean.getTripEventsForCompanyResponsible(null, 7L));
        assertThrows(AccessDeniedException.class,
                () -> bean.getTripEventsForCompanyResponsible(0L, 7L));
        assertEquals(0, eventQueries);
    }

    @Test
    void deniesAnotherCompanyBeforeReadingItsEvents() {
        trip.getVehicle().setCompanyId(2L);
        assertThrows(AccessDeniedException.class,
                () -> bean.getTripEventsForCompanyResponsible(RESPONSIBLE_USER_ID, 7L));
        assertEquals(0, eventQueries);
    }

    @Test
    void reportsInvalidAndMissingTrip() {
        var invalid = assertThrows(ServiceException.class,
                () -> bean.getTripEventsForCompanyResponsible(RESPONSIBLE_USER_ID, 0L));
        assertEquals(ServiceException.Type.VALIDATION, invalid.getType());
        trip = null;
        var missing = assertThrows(ServiceException.class,
                () -> bean.getTripEventsForCompanyResponsible(RESPONSIBLE_USER_ID, 7L));
        assertEquals(ServiceException.Type.NOT_FOUND, missing.getType());
        assertEquals(0, eventQueries);
    }

    @Test
    void returnsEmptyListBeforeDriverSyncs() {
        assertEquals(List.of(), bean.getTripEventsForCompanyResponsible(RESPONSIBLE_USER_ID, 7L));
    }

    @Test
    void exposesVolumeAndIncidentWithTheirOriginalTimeAndId() {
        TripEvent load = event("PARTIAL_LOAD", "2026-10-28T09:00:00-03:00");
        load.setEventVolume(new BigDecimal("12.50"));
        TripEvent incident = event("INCIDENT", "2026-10-28T09:30:00-03:00");
        incident.setDescription("Demora por obras");
        events = List.of(load, incident);
        var result = bean.getTripEventsForCompanyResponsible(RESPONSIBLE_USER_ID, 7L);
        assertEquals(2, result.size());
        assertEquals("12.50", result.get(0).getPayload());
        assertEquals(load.getId().toString(), result.get(0).getId());
        assertEquals(7L, result.get(0).getTripId());
        assertEquals("INCIDENT", result.get(1).getType());
        assertEquals("Demora por obras", result.get(1).getDescription());
        assertEquals(incident.getEventAt(), result.get(1).getEventAt());
    }

    private Object nativeQuery(boolean isRoleQuery) {
        return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Query.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "setParameter" -> proxy;
                    case "getSingleResult" -> responsibleRoleCount;
                    case "getResultList" -> membershipCompanyId == null ? List.of() : List.of(membershipCompanyId);
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private Object typedEventsQuery() {
        return Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{TypedQuery.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "setParameter" -> proxy;
                    case "getResultList" -> events;
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private TripEvent event(String type, String at) {
        TripEvent entry = new TripEvent();
        entry.setId(UUID.randomUUID());
        entry.setTrip(trip);
        entry.setType(type);
        entry.setEventAt(OffsetDateTime.parse(at));
        return entry;
    }
}
