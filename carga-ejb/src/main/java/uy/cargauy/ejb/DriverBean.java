package uy.cargauy.ejb;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import uy.cargauy.common.dto.AssignedTripDto;
import uy.cargauy.common.dto.EventRegistrationDto;
import uy.cargauy.common.dto.EventRegistrationDto.EventItemDto;
import uy.cargauy.common.dto.EventResponseDto;
import uy.cargauy.common.dto.EventResponseDto.EventResultDto;
import uy.cargauy.entity.Trip;
import uy.cargauy.entity.TripEvent;
import uy.cargauy.entity.Vehicle;

@Stateless
public class DriverBean {

    public static final String STATUS_ASSIGNED = "ASSIGNED";
    public static final String STATUS_IN_PROGRESS = "IN_PROGRESS";
    public static final String STATUS_FINISHED = "FINISHED";

    public static final String EVENT_TRIP_START = "TRIP_START";
    public static final String EVENT_TRIP_END = "TRIP_END";
    public static final String EVENT_INCIDENT = "INCIDENT";
    public static final String EVENT_PARTIAL_LOAD = "PARTIAL_LOAD";
    public static final String EVENT_PARTIAL_UNLOAD = "PARTIAL_UNLOAD";

    private static final Set<String> VALID_EVENT_TYPES = Set.of(
            EVENT_TRIP_START,
            EVENT_TRIP_END,
            EVENT_INCIDENT,
            EVENT_PARTIAL_LOAD,
            EVENT_PARTIAL_UNLOAD
    );

    @PersistenceContext(unitName = "cargaPU")
    private EntityManager entityManager;

    public DriverBean() {
    }

    DriverBean(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * Consulta y obtiene el viaje asignado activo para un chofer en especifico.
     *
     * @param driverUserId Identificador unico del usuario con rol DRIVER.
     * @return Optional con el DTO del viaje asignado, o vacio si no tiene viaje (204 No Content).
     */
    public Optional<AssignedTripDto> getAssignedTrip(Long driverUserId) {
        if (driverUserId == null) {
            return Optional.empty();
        }

        Trip trip = entityManager.createQuery("""
                select t from Trip t
                join fetch t.guide
                join fetch t.vehicle
                where t.driverUserId = :driverId
                order by t.id desc
                """, Trip.class)
                .setParameter("driverId", driverUserId)
                .setMaxResults(1)
                .getResultStream()
                .findFirst()
                .orElse(null);

        if (trip == null) {
            return Optional.empty();
        }

        List<TripEvent> events = findTripEvents(trip.getId());
        String currentStatus = computeStatus(events);
        long currentVersion = 1L + events.size();
        BigDecimal currentVolume = computeCurrentVolume(trip.getCargoVolume(), events);

        trip.setStatus(currentStatus);
        trip.setVersion((int) currentVersion);

        AssignedTripDto dto = new AssignedTripDto();
        dto.setTripId(trip.getId());
        dto.setGuideId(trip.getGuide().getId());
        dto.setStatus(currentStatus);
        dto.setVersion(currentVersion);
        dto.setOrigin(trip.getOrigin());
        dto.setDestination(trip.getDestination());
        dto.setClientIndustry(trip.getClientIndustry());
        dto.setCargoVolume(currentVolume);
        dto.setGuideAt(trip.getGuideAt() != null ? trip.getGuideAt().toString() : null);

        Vehicle v = trip.getVehicle();
        dto.setVehicle(new AssignedTripDto.VehicleDto(
                v.getLicensePlate(),
                v.getBrand(),
                v.getModel(),
                v.getLoadCapacity()
        ));

        return Optional.of(dto);
    }

    /**
     * Registra un lote de eventos (o un evento individual) de forma idempotente.
     * Si el UUID ya fue procesado anteriormente, devuelve DUPLICATE sin duplicar filas.
     */
    public EventResponseDto registerEvent(Long driverUserId, EventRegistrationDto request) {
        if (driverUserId == null) {
            throw new SecurityException("Usuario chofer no autenticado.");
        }
        if (request == null) {
            throw new IllegalArgumentException("El cuerpo de la solicitud no puede ser nulo.");
        }

        boolean batchMode = request.getEvents() != null && !request.getEvents().isEmpty();
        List<EventItemDto> items = batchMode ? request.getEvents() : List.of(request.toSingleItem());

        List<EventResultDto> results = new ArrayList<>(items.size());
        EventResponseDto respuesta = new EventResponseDto();

        for (EventItemDto item : items) {
            EventResultDto result = procesarItem(driverUserId, item, !batchMode, respuesta);
            results.add(result);
        }

        respuesta.setResults(results);
        return respuesta;
    }

    private EventResultDto procesarItem(
            Long driverUserId,
            EventItemDto item,
            boolean strictSingleMode,
            EventResponseDto respuesta) {

        String rawId = item == null ? null : item.getId();
        UUID eventUuid;
        try {
            if (rawId == null || rawId.isBlank()) {
                throw new IllegalArgumentException("INVALID_EVENT_ID");
            }
            eventUuid = UUID.fromString(rawId.trim());
        } catch (IllegalArgumentException e) {
            if (strictSingleMode) {
                throw new IllegalArgumentException("El id del evento no es un UUID valido.");
            }
            return EventResultDto.rejected(rawId, "INVALID_EVENT_ID");
        }

        // 1. Control de idempotencia: verificar si el UUID ya existe en trip_event
        TripEvent existente = entityManager.find(TripEvent.class, eventUuid);
        if (existente != null) {
            Trip existingTrip = existente.getTrip();
            if (existingTrip != null && !driverUserId.equals(existingTrip.getDriverUserId())) {
                throw new SecurityException("El chofer autenticado no esta asignado al viaje indicado.");
            }
            List<TripEvent> events = existingTrip != null ? findTripEvents(existingTrip.getId()) : List.of();
            String status = computeStatus(events);
            int version = 1 + events.size();

            respuesta.setEventId(eventUuid.toString());
            if (existingTrip != null) {
                respuesta.setTripId(existingTrip.getId());
            }
            respuesta.setCurrentTripStatus(status);
            respuesta.setVersion(version);
            respuesta.setProcessedAt(existente.getEventAt());
            respuesta.setMessage("Evento ya procesado anteriormente (idempotencia).");

            return EventResultDto.duplicate(eventUuid.toString());
        }

        // 2. Validar viaje y pertenencia al chofer autenticado (autorizacion en capa de servicios)
        if (item.getTripId() == null) {
            if (strictSingleMode) {
                throw new IllegalArgumentException("El tripId es obligatorio.");
            }
            return EventResultDto.rejected(eventUuid.toString(), "MISSING_TRIP_ID");
        }

        Trip trip = entityManager.find(Trip.class, item.getTripId());
        if (trip == null) {
            if (strictSingleMode) {
                throw new IllegalArgumentException("No existe el viaje indicado.");
            }
            return EventResultDto.rejected(eventUuid.toString(), "TRIP_NOT_FOUND");
        }

        if (!driverUserId.equals(trip.getDriverUserId())) {
            throw new SecurityException("El chofer autenticado no esta asignado al viaje indicado.");
        }

        // 3. Validar tipo de evento y reglas de negocio (transicion de estado y volumenes)
        String normalizedType = normalizeEventType(item.getType());
        if (normalizedType == null || !VALID_EVENT_TYPES.contains(normalizedType)) {
            if (strictSingleMode) {
                throw new IllegalArgumentException("Tipo de evento invalido: " + item.getType());
            }
            return EventResultDto.rejected(eventUuid.toString(), "INVALID_EVENT_TYPE");
        }

        List<TripEvent> currentEvents = findTripEvents(trip.getId());
        String currentStatus = computeStatus(currentEvents);
        BigDecimal currentVolume = computeCurrentVolume(trip.getCargoVolume(), currentEvents);

        String validationError = validateBusinessRules(
                normalizedType,
                currentStatus,
                currentVolume,
                trip.getVehicle() != null ? trip.getVehicle().getLoadCapacity() : null,
                item.getVolume(),
                item.getDescription()
        );

        if (validationError != null) {
            if (strictSingleMode) {
                throw new IllegalArgumentException(validationError);
            }
            return EventResultDto.rejected(eventUuid.toString(), validationError);
        }

        // 4. Persistir el nuevo evento
        TripEvent nuevoEvento = new TripEvent();
        nuevoEvento.setId(eventUuid);
        nuevoEvento.setTrip(trip);
        nuevoEvento.setEventType(normalizedType);
        nuevoEvento.setEventAt(item.getEventAt() != null ? item.getEventAt() : OffsetDateTime.now());
        if (item.getVolume() != null) {
            nuevoEvento.setEventVolume(BigDecimal.valueOf(item.getVolume()));
        }
        nuevoEvento.setIncidentDescription(item.getDescription());

        entityManager.persist(nuevoEvento);
        entityManager.flush();

        String nextStatus = switch (normalizedType) {
            case EVENT_TRIP_START -> STATUS_IN_PROGRESS;
            case EVENT_TRIP_END -> STATUS_FINISHED;
            default -> currentStatus;
        };
        int nextVersion = 1 + currentEvents.size() + 1;
        trip.setStatus(nextStatus);
        trip.setVersion(nextVersion);

        respuesta.setEventId(eventUuid.toString());
        respuesta.setTripId(trip.getId());
        respuesta.setCurrentTripStatus(nextStatus);
        respuesta.setVersion(nextVersion);
        respuesta.setProcessedAt(OffsetDateTime.now());
        respuesta.setMessage("Evento registrado correctamente.");

        return EventResultDto.created(eventUuid.toString());
    }

    private List<TripEvent> findTripEvents(Long tripId) {
        if (tripId == null) {
            return List.of();
        }
        return entityManager.createQuery("""
                select e from TripEvent e
                where e.trip.id = :tripId
                order by e.eventAt asc
                """, TripEvent.class)
                .setParameter("tripId", tripId)
                .getResultList();
    }

    private String computeStatus(List<TripEvent> events) {
        String status = STATUS_ASSIGNED;
        for (TripEvent event : events) {
            if (EVENT_TRIP_START.equals(event.getEventType())) {
                status = STATUS_IN_PROGRESS;
            } else if (EVENT_TRIP_END.equals(event.getEventType())) {
                status = STATUS_FINISHED;
            }
        }
        return status;
    }

    private BigDecimal computeCurrentVolume(BigDecimal initialVolume, List<TripEvent> events) {
        BigDecimal volume = initialVolume != null ? initialVolume : BigDecimal.ZERO;
        for (TripEvent event : events) {
            if (event.getEventVolume() == null) {
                continue;
            }
            if (EVENT_PARTIAL_LOAD.equals(event.getEventType())) {
                volume = volume.add(event.getEventVolume());
            } else if (EVENT_PARTIAL_UNLOAD.equals(event.getEventType())) {
                volume = volume.subtract(event.getEventVolume()).max(BigDecimal.ZERO);
            }
        }
        return volume;
    }

    private String normalizeEventType(String rawType) {
        if (rawType == null || rawType.isBlank()) {
            return null;
        }
        return switch (rawType.trim()) {
            case "TripStart", "TRIP_START" -> EVENT_TRIP_START;
            case "TripCompleted", "ArrivalDestination", "TRIP_END" -> EVENT_TRIP_END;
            case "IncidentReported", "INCIDENT" -> EVENT_INCIDENT;
            case "PartialLoad", "PARTIAL_LOAD" -> EVENT_PARTIAL_LOAD;
            case "PartialUnload", "PARTIAL_UNLOAD" -> EVENT_PARTIAL_UNLOAD;
            default -> rawType.trim().toUpperCase();
        };
    }

    private String validateBusinessRules(
            String type,
            String currentStatus,
            BigDecimal currentVolume,
            BigDecimal loadCapacity,
            Double eventVolume,
            String description) {

        if (STATUS_FINISHED.equals(currentStatus)) {
            return "INVALID_TRANSITION";
        }

        switch (type) {
            case EVENT_TRIP_START -> {
                if (!STATUS_ASSIGNED.equals(currentStatus)) {
                    return "INVALID_TRANSITION";
                }
            }
            case EVENT_TRIP_END -> {
                if (!STATUS_IN_PROGRESS.equals(currentStatus)) {
                    return "INVALID_TRANSITION";
                }
            }
            case EVENT_INCIDENT -> {
                if (description == null || description.isBlank()) {
                    return "INCIDENT_DESCRIPTION_REQUIRED";
                }
            }
            case EVENT_PARTIAL_LOAD -> {
                if (!STATUS_IN_PROGRESS.equals(currentStatus)) {
                    return "INVALID_TRANSITION";
                }
                if (eventVolume == null || eventVolume <= 0) {
                    return "VOLUME_REQUIRED";
                }
                BigDecimal added = BigDecimal.valueOf(eventVolume);
                if (loadCapacity != null && currentVolume.add(added).compareTo(loadCapacity) > 0) {
                    return "VOLUME_EXCEEDED";
                }
            }
            case EVENT_PARTIAL_UNLOAD -> {
                if (!STATUS_IN_PROGRESS.equals(currentStatus)) {
                    return "INVALID_TRANSITION";
                }
                if (eventVolume == null || eventVolume <= 0) {
                    return "VOLUME_REQUIRED";
                }
                BigDecimal removed = BigDecimal.valueOf(eventVolume);
                if (currentVolume.compareTo(removed) < 0) {
                    return "VOLUME_EXCEEDED";
                }
            }
            default -> {
                return "INVALID_EVENT_TYPE";
            }
        }
        return null;
    }
}
