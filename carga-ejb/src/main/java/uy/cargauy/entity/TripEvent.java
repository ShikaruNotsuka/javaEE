package uy.cargauy.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcType;
import org.hibernate.dialect.PostgreSQLEnumJdbcType;

@Entity
@Table(name = "trip_event")
public class TripEvent implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id; // UUID generado en el dispositivo movil para garantizar idempotencia

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false)
    private TripEventType eventType;

    @Column(name = "event_at", nullable = false)
    private OffsetDateTime eventAt;

    @Column(name = "event_volume", precision = 12, scale = 2)
    private BigDecimal eventVolume;

    @Column(name = "incident_description", columnDefinition = "text")
    private String incidentDescription;

    @Column(name = "photo_url", columnDefinition = "text")
    private String photoUrl;

    public TripEvent() {
    }

    @PrePersist
    private void beforeInsert() {
        if (eventAt == null) {
            eventAt = OffsetDateTime.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public void setId(UUID id) {
        this.id = id;
    }

    public Trip getTrip() {
        return trip;
    }

    public void setTrip(Trip trip) {
        this.trip = trip;
    }

    public String getEventType() {
        return eventType != null ? eventType.name() : null;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType != null ? TripEventType.valueOf(eventType) : null;
    }

    public TripEventType getEventTypeEnum() {
        return eventType;
    }

    public void setEventType(TripEventType eventType) {
        this.eventType = eventType;
    }

    public String getType() {
        return getEventType();
    }

    public void setType(String type) {
        setEventType(type);
    }

    public OffsetDateTime getEventAt() {
        return eventAt;
    }

    public void setEventAt(OffsetDateTime eventAt) {
        this.eventAt = eventAt;
    }

    public BigDecimal getEventVolume() {
        return eventVolume;
    }

    public void setEventVolume(BigDecimal eventVolume) {
        this.eventVolume = eventVolume;
    }

    public BigDecimal getVolume() {
        return eventVolume;
    }

    public void setVolume(BigDecimal volume) {
        this.eventVolume = volume;
    }

    public String getIncidentDescription() {
        return incidentDescription;
    }

    public void setIncidentDescription(String incidentDescription) {
        this.incidentDescription = incidentDescription;
    }

    public String getDescription() {
        return incidentDescription;
    }

    public void setDescription(String description) {
        this.incidentDescription = description;
    }

    public String getPhotoUrl() {
        return photoUrl;
    }

    public void setPhotoUrl(String photoUrl) {
        this.photoUrl = photoUrl;
    }
}
