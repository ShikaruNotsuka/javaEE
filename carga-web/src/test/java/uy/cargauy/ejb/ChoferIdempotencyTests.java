package uy.cargauy.ejb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uy.cargauy.common.dto.EventRegistrationDto;
import uy.cargauy.common.dto.EventRegistrationDto.EventItemDto;
import uy.cargauy.common.dto.EventResponseDto;
import uy.cargauy.common.dto.AssignedTripDto;
import uy.cargauy.entity.Guide;
import uy.cargauy.entity.Trip;
import uy.cargauy.entity.TripEvent;
import uy.cargauy.entity.Vehicle;

class ChoferIdempotencyTests {

    private static final Long DRIVER_ID = 7L;
    private static final Long OTHER_DRIVER_ID = 99L;
    private static final Long TRIP_ID = 101L;

    private Map<Long, Trip> tripsTable;
    private Map<UUID, TripEvent> tripEventsTable;
    private DriverBean driverBean;

    @BeforeEach
    void setUp() {
        tripsTable = new LinkedHashMap<>();
        tripEventsTable = new LinkedHashMap<>();

        Guide guide = new Guide();
        guide.setId(5001L);
        guide.setOrigin("Puerto de Montevideo");
        guide.setDestination("Planta Durazno - Ruta 5 Km 183");
        guide.setClientIndustry("Forestal / Celulosa");
        guide.setCargoVolume(new BigDecimal("28.50"));
        guide.setGuideAt(OffsetDateTime.parse("2026-10-18T08:30:00-03:00"));

        Vehicle vehicle = new Vehicle();
        vehicle.setId(10L);
        vehicle.setCompanyId(3L);
        vehicle.setLicensePlate("ATP 1234");
        vehicle.setBrand("Scania");
        vehicle.setModel("R450");
        vehicle.setWeight(new BigDecimal("12.00"));
        vehicle.setLoadCapacity(new BigDecimal("30.00"));

        Trip trip = new Trip();
        trip.setId(TRIP_ID);
        trip.setGuide(guide);
        trip.setVehicle(vehicle);
        trip.setManagedByUserId(15L);
        trip.setDriverUserId(DRIVER_ID);

        tripsTable.put(TRIP_ID, trip);
        driverBean = new DriverBean(createInMemoryEntityManager());
    }

    @Test
    @DisplayName("Enviar el mismo evento dos veces inserta una sola fila en trip_event (idempotencia por UUID)")
    void duplicateEventIsIdempotentAndInsertsSingleRow() {
        String eventId = "b4e8c12a-7f62-4b21-99e1-23847f912b3c";
        EventItemDto startEvent = new EventItemDto(
                eventId,
                TRIP_ID,
                "TRIP_START",
                OffsetDateTime.parse("2026-10-18T10:30:00-03:00"),
                null,
                null
        );

        EventRegistrationDto batchRequest = new EventRegistrationDto();
        batchRequest.setEvents(List.of(startEvent));

        // 1er envio: CREATED
        EventResponseDto firstResponse = driverBean.registerEvent(DRIVER_ID, batchRequest);
        assertEquals(1, firstResponse.getResults().size());
        assertEquals(EventResponseDto.RESULT_CREATED, firstResponse.getResults().get(0).getResult());
        assertNull(firstResponse.getResults().get(0).getError());
        assertEquals(1, tripEventsTable.size(), "Debe existir exactamente 1 fila en trip_event");

        // 2do envio (reintento de sincronizacion con el mismo UUID): DUPLICATE
        EventResponseDto secondResponse = driverBean.registerEvent(DRIVER_ID, batchRequest);
        assertEquals(1, secondResponse.getResults().size());
        assertEquals(EventResponseDto.RESULT_DUPLICATE, secondResponse.getResults().get(0).getResult());
        assertEquals(1, tripEventsTable.size(), "No debe duplicarse la fila en trip_event");
    }

    @Test
    @DisplayName("Obtener viaje asignado devuelve los datos alineados con la base y actualiza el estado tras iniciar")
    void getAssignedTripReflectsTripStateAndGuideData() {
        Optional<AssignedTripDto> initial = driverBean.getAssignedTrip(DRIVER_ID);
        assertTrue(initial.isPresent());
        assertEquals(TRIP_ID, initial.get().getTripId());
        assertEquals(5001L, initial.get().getGuideId());
        assertEquals("ASSIGNED", initial.get().getStatus());
        assertEquals(1L, initial.get().getVersion());
        assertEquals("ATP 1234", initial.get().getVehicle().getLicensePlate());
        assertEquals(new BigDecimal("30.00"), initial.get().getVehicle().getLoadCapacity());

        // Iniciar viaje
        EventRegistrationDto startReq = new EventRegistrationDto();
        startReq.setEvents(List.of(new EventItemDto(
                UUID.randomUUID().toString(),
                TRIP_ID,
                "TRIP_START",
                OffsetDateTime.now(),
                null,
                null
        )));
        driverBean.registerEvent(DRIVER_ID, startReq);

        Optional<AssignedTripDto> afterStart = driverBean.getAssignedTrip(DRIVER_ID);
        assertTrue(afterStart.isPresent());
        assertEquals("IN_PROGRESS", afterStart.get().getStatus());
        assertEquals(2L, afterStart.get().getVersion());
    }

    @Test
    @DisplayName("Rechaza eventos de otro chofer con SecurityException (403 Forbidden)")
    void rejectsEventFromAnotherDriver() {
        EventRegistrationDto request = new EventRegistrationDto();
        request.setEvents(List.of(new EventItemDto(
                UUID.randomUUID().toString(),
                TRIP_ID,
                "TRIP_START",
                OffsetDateTime.now(),
                null,
                null
        )));

        assertThrows(SecurityException.class, () -> driverBean.registerEvent(OTHER_DRIVER_ID, request));
        assertTrue(tripEventsTable.isEmpty());
    }

    @Test
    @DisplayName("Un chofer no ve el viaje asignado a otro chofer (Q1)")
    void driverDoesNotSeeAnotherDriversTrip() {
        assertTrue(driverBean.getAssignedTrip(OTHER_DRIVER_ID).isEmpty());
    }

    @Test
    @DisplayName("Valida transiciones de estado, descripcion en incidentes y limite de capacidad del vehiculo")
    void validatesStateTransitionsAndVolumeCapacity() {
        // 1. Intentar finalizar antes de iniciar -> REJECTED (INVALID_TRANSITION)
        EventRegistrationDto endBeforeStart = new EventRegistrationDto();
        endBeforeStart.setEvents(List.of(new EventItemDto(
                UUID.randomUUID().toString(),
                TRIP_ID,
                "TRIP_END",
                OffsetDateTime.now(),
                null,
                null
        )));
        EventResponseDto r1 = driverBean.registerEvent(DRIVER_ID, endBeforeStart);
        assertEquals(EventResponseDto.RESULT_REJECTED, r1.getResults().get(0).getResult());
        assertEquals("INVALID_TRANSITION", r1.getResults().get(0).getError());

        // 2. Iniciar viaje -> CREATED
        EventRegistrationDto start = new EventRegistrationDto();
        start.setEvents(List.of(new EventItemDto(
                UUID.randomUUID().toString(),
                TRIP_ID,
                "TRIP_START",
                OffsetDateTime.now(),
                null,
                null
        )));
        assertEquals(EventResponseDto.RESULT_CREATED,
                driverBean.registerEvent(DRIVER_ID, start).getResults().get(0).getResult());

        // 3. Incidente sin descripcion -> REJECTED (INCIDENT_DESCRIPTION_REQUIRED)
        EventRegistrationDto badIncident = new EventRegistrationDto();
        badIncident.setEvents(List.of(new EventItemDto(
                UUID.randomUUID().toString(),
                TRIP_ID,
                "INCIDENT",
                OffsetDateTime.now(),
                null,
                "   "
        )));
        EventResponseDto r2 = driverBean.registerEvent(DRIVER_ID, badIncident);
        assertEquals(EventResponseDto.RESULT_REJECTED, r2.getResults().get(0).getResult());
        assertEquals("INCIDENT_DESCRIPTION_REQUIRED", r2.getResults().get(0).getError());

        // 4. Carga parcial que supera la capacidad (28.50 + 5.00 > 30.00) -> REJECTED (VOLUME_EXCEEDED)
        EventRegistrationDto overload = new EventRegistrationDto();
        overload.setEvents(List.of(new EventItemDto(
                UUID.randomUUID().toString(),
                TRIP_ID,
                "PARTIAL_LOAD",
                OffsetDateTime.now(),
                5.0,
                null
        )));
        EventResponseDto r3 = driverBean.registerEvent(DRIVER_ID, overload);
        assertEquals(EventResponseDto.RESULT_REJECTED, r3.getResults().get(0).getResult());
        assertEquals("VOLUME_EXCEEDED", r3.getResults().get(0).getError());
    }

    @SuppressWarnings("unchecked")
    private EntityManager createInMemoryEntityManager() {
        return (EntityManager) Proxy.newProxyInstance(
                EntityManager.class.getClassLoader(),
                new Class<?>[]{EntityManager.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("find".equals(name)) {
                        Class<?> entityClass = (Class<?>) args[0];
                        Object pk = args[1];
                        if (Trip.class.equals(entityClass)) {
                            return tripsTable.get(pk);
                        }
                        if (TripEvent.class.equals(entityClass)) {
                            return tripEventsTable.get(pk);
                        }
                        return null;
                    }
                    if ("persist".equals(name)) {
                        Object entity = args[0];
                        if (entity instanceof TripEvent event) {
                            tripEventsTable.put(event.getId(), event);
                        } else if (entity instanceof Trip trip) {
                            tripsTable.put(trip.getId(), trip);
                        }
                        return null;
                    }
                    if ("flush".equals(name)) {
                        return null;
                    }
                    if ("createQuery".equals(name)) {
                        String ql = (String) args[0];
                        Class<?> resultClass = (Class<?>) args[1];
                        return createTypedQuery(ql, resultClass);
                    }
                    return null;
                }
        );
    }

    @SuppressWarnings("unchecked")
    private <T> TypedQuery<T> createTypedQuery(String ql, Class<T> resultClass) {
        Map<String, Object> params = new LinkedHashMap<>();
        return (TypedQuery<T>) Proxy.newProxyInstance(
                TypedQuery.class.getClassLoader(),
                new Class<?>[]{TypedQuery.class},
                (proxy, method, args) -> {
                    String name = method.getName();
                    if ("setParameter".equals(name)) {
                        params.put((String) args[0], args[1]);
                        return proxy;
                    }
                    if ("setMaxResults".equals(name)) {
                        return proxy;
                    }
                    if ("getResultList".equals(name) || "getResultStream".equals(name)) {
                        List<Object> list = new ArrayList<>();
                        if (Trip.class.equals(resultClass)) {
                            Long driverId = (Long) params.get("driverId");
                            tripsTable.values().stream()
                                    .filter(t -> driverId != null && driverId.equals(t.getDriverUserId()))
                                    .forEach(list::add);
                        } else if (TripEvent.class.equals(resultClass)) {
                            Long tripId = (Long) params.get("tripId");
                            tripEventsTable.values().stream()
                                    .filter(e -> e.getTrip() != null && tripId != null && tripId.equals(e.getTrip().getId()))
                                    .sorted(Comparator.comparing(TripEvent::getEventAt))
                                    .forEach(list::add);
                        }
                        return "getResultStream".equals(name) ? list.stream() : list;
                    }
                    return null;
                }
        );
    }
}
