package uy.cargauy.common.dto;

import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * DTO que modela la respuesta al registrar uno o varios eventos de viaje
 * de forma idempotente (CREATED | DUPLICATE | REJECTED).
 */
public class EventResponseDto implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final String RESULT_CREATED = "CREATED";
    public static final String RESULT_DUPLICATE = "DUPLICATE";
    public static final String RESULT_REJECTED = "REJECTED";

    private List<EventResultDto> results = List.of();

    // Campos adicionales para respuesta individual
    private String eventId;
    private Long tripId;
    private String currentTripStatus;
    private int version;
    private OffsetDateTime processedAt;
    private String message;

    public EventResponseDto() {
    }

    public EventResponseDto(List<EventResultDto> results) {
        this.results = results == null ? List.of() : List.copyOf(results);
    }

    public List<EventResultDto> getResults() {
        return results;
    }

    public void setResults(List<EventResultDto> results) {
        this.results = results == null ? List.of() : List.copyOf(results);
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public Long getTripId() {
        return tripId;
    }

    public void setTripId(Long tripId) {
        this.tripId = tripId;
    }

    public String getCurrentTripStatus() {
        return currentTripStatus;
    }

    public void setCurrentTripStatus(String currentTripStatus) {
        this.currentTripStatus = currentTripStatus;
    }

    public int getVersion() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public OffsetDateTime getProcessedAt() {
        return processedAt;
    }

    public void setProcessedAt(OffsetDateTime processedAt) {
        this.processedAt = processedAt;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public static class EventResultDto implements Serializable {

        private static final long serialVersionUID = 1L;

        private String id;
        private String result;
        private String error;

        public EventResultDto() {
        }

        public EventResultDto(String id, String result, String error) {
            this.id = id;
            this.result = result;
            this.error = error;
        }

        public static EventResultDto created(String id) {
            return new EventResultDto(id, RESULT_CREATED, null);
        }

        public static EventResultDto duplicate(String id) {
            return new EventResultDto(id, RESULT_DUPLICATE, null);
        }

        public static EventResultDto rejected(String id, String error) {
            return new EventResultDto(id, RESULT_REJECTED, error);
        }

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getResult() {
            return result;
        }

        public void setResult(String result) {
            this.result = result;
        }

        public String getError() {
            return error;
        }

        public void setError(String error) {
            this.error = error;
        }
    }
}
