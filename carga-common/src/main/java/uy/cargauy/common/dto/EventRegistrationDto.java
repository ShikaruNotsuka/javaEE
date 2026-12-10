package uy.cargauy.common.dto;

import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * DTO para el registro de eventos operativos en ruta.
 * Soporta tanto el envio en lote desde la app movil ({ "events": [...] })
 * como el envio de un evento individual.
 */
public class EventRegistrationDto implements Serializable {

    private static final long serialVersionUID = 1L;

    // Lista de eventos cuando se envia un lote desde la app movil
    private List<EventItemDto> events;

    // Campos de evento individual (compatibilidad directa y lote de 1 elemento)
    private String id;
    private Long tripId;
    private String type;
    private OffsetDateTime eventAt;
    private Double volume;
    private String description;

    // Alias de retrocompatibilidad
    private Double latitude;
    private Double longitude;

    public EventRegistrationDto() {
    }

    public List<EventItemDto> getEvents() {
        return events;
    }

    public void setEvents(List<EventItemDto> events) {
        this.events = events;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getEventId() {
        return id;
    }

    public void setEventId(String eventId) {
        this.id = eventId;
    }

    public Long getTripId() {
        return tripId;
    }

    public void setTripId(Long tripId) {
        this.tripId = tripId;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getTipoEvento() {
        return type;
    }

    public void setTipoEvento(String tipoEvento) {
        this.type = tipoEvento;
    }

    public OffsetDateTime getEventAt() {
        return eventAt;
    }

    public void setEventAt(OffsetDateTime eventAt) {
        this.eventAt = eventAt;
    }

    public OffsetDateTime getTimestamp() {
        return eventAt;
    }

    public void setTimestamp(OffsetDateTime timestamp) {
        this.eventAt = timestamp;
    }

    public Double getVolume() {
        return volume;
    }

    public void setVolume(Double volume) {
        this.volume = volume;
    }

    public Double getEventVolume() {
        return volume;
    }

    public void setEventVolume(Double eventVolume) {
        this.volume = eventVolume;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getComentarios() {
        return description;
    }

    public void setComentarios(String comentarios) {
        this.description = comentarios;
    }

    public Double getLatitude() {
        return latitude;
    }

    public void setLatitude(Double latitude) {
        this.latitude = latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public void setLongitude(Double longitude) {
        this.longitude = longitude;
    }

    public EventItemDto toSingleItem() {
        EventItemDto item = new EventItemDto();
        item.setId(id);
        item.setTripId(tripId);
        item.setType(type);
        item.setEventAt(eventAt);
        item.setVolume(volume);
        item.setDescription(description);
        return item;
    }

    public static class EventItemDto implements Serializable {

        private static final long serialVersionUID = 1L;

        private String id;
        private Long tripId;
        private String type;
        private OffsetDateTime eventAt;
        private Double volume;
        private String description;

        public EventItemDto() {
        }

        public EventItemDto(String id, Long tripId, String type, OffsetDateTime eventAt, Double volume, String description) {
            this.id = id;
            this.tripId = tripId;
            this.type = type;
            this.eventAt = eventAt;
            this.volume = volume;
            this.description = description;
        }

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public Long getTripId() {
            return tripId;
        }

        public void setTripId(Long tripId) {
            this.tripId = tripId;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public OffsetDateTime getEventAt() {
            return eventAt;
        }

        public void setEventAt(OffsetDateTime eventAt) {
            this.eventAt = eventAt;
        }

        public Double getVolume() {
            return volume;
        }

        public void setVolume(Double volume) {
            this.volume = volume;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }
    }
}
