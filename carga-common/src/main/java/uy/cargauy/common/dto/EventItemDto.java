package uy.cargauy.common.dto;

import java.time.OffsetDateTime;

public class EventItemDto {
    private String id;
    private Long tripId;
    private String type;
    private OffsetDateTime eventAt;
    private String payload;
    private String description;

    public EventItemDto() {}

    public EventItemDto(String id, Long tripId, String type, OffsetDateTime eventAt, String payload, String description) {
        this.id = id;
        this.tripId = tripId;
        this.type = type;
        this.eventAt = eventAt;
        this.payload = payload;
        this.description = description;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public Long getTripId() { return tripId; }
    public void setTripId(Long tripId) { this.tripId = tripId; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public OffsetDateTime getEventAt() { return eventAt; }
    public void setEventAt(OffsetDateTime eventAt) { this.eventAt = eventAt; }

    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}
