package uy.cargauy.ejb.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.List;

// Los nodos mandan campos extra (tripId, vehicleId, events...) que el central no usa.
@JsonIgnoreProperties(ignoreUnknown = true)
public class TrackingPositionDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @JsonProperty("peripheralNodeId")
    private Long peripheralNodeId;

    @JsonProperty("licensePlate")
    private String licensePlate;

    @JsonProperty("vehicleId")
    private Long vehicleId;

    @JsonProperty("tripId")
    private Long tripId;

    @JsonProperty("latitude")
    private Double latitude;

    @JsonProperty("longitude")
    private Double longitude;

    @JsonProperty("recordedAt")
    private OffsetDateTime recordedAt;

    @JsonProperty("events")
    private List<TrackingEventDto> events;

    public TrackingPositionDto() {
    }

    public Long getPeripheralNodeId() {
        return peripheralNodeId;
    }

    public void setPeripheralNodeId(Long peripheralNodeId) {
        this.peripheralNodeId = peripheralNodeId;
    }

    public String getLicensePlate() {
        return licensePlate;
    }

    public void setLicensePlate(String licensePlate) {
        this.licensePlate = licensePlate;
    }

    public Long getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(Long vehicleId) {
        this.vehicleId = vehicleId;
    }

    public Long getTripId() {
        return tripId;
    }

    public void setTripId(Long tripId) {
        this.tripId = tripId;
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

    public OffsetDateTime getRecordedAt() {
        return recordedAt;
    }

    public void setRecordedAt(OffsetDateTime recordedAt) {
        this.recordedAt = recordedAt;
    }

    public List<TrackingEventDto> getEvents() {
        return events;
    }

    public void setEvents(List<TrackingEventDto> events) {
        this.events = events;
    }
}
