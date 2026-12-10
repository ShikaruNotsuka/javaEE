package uy.cargauy.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.hibernate.annotations.JdbcType;
import org.hibernate.dialect.PostgreSQLEnumJdbcType;

@Entity
@Table(name = "inspection_case")
public class InspectionCase implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false)
    private Vehicle vehicle;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_id")
    private Trip trip;

    @Column(name = "case_type", nullable = false, length = 120)
    private String caseType;

    @JdbcType(PostgreSQLEnumJdbcType.class)
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private InspectionCaseStatus status = InspectionCaseStatus.DETECTED;

    @Column(name = "evidence", columnDefinition = "text")
    private String evidence;

    @Column(name = "originated_at", nullable = false, updatable = false)
    private OffsetDateTime originatedAt;

    @Column(name = "deadline_at")
    private OffsetDateTime deadlineAt;

    @Column(name = "dedup_key", length = 160, unique = true)
    private String dedupKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "weighing_id")
    private Weighing weighing;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tracking_position_id")
    private TrackingPosition trackingPosition;

    @Column(name = "trip_event_id")
    private UUID tripEventId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_event_id", insertable = false, updatable = false)
    private TripEvent tripEvent;

    public InspectionCase() {
    }

    @PrePersist
    private void beforeInsert() {
        if (status == null) {
            status = InspectionCaseStatus.DETECTED;
        }
        if (originatedAt == null) {
            originatedAt = OffsetDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Vehicle getVehicle() {
        return vehicle;
    }

    public void setVehicle(Vehicle vehicle) {
        this.vehicle = vehicle;
    }

    public Trip getTrip() {
        return trip;
    }

    public void setTrip(Trip trip) {
        this.trip = trip;
    }

    public String getCaseType() {
        return caseType;
    }

    public void setCaseType(String caseType) {
        this.caseType = caseType;
    }

    public InspectionCaseStatus getStatus() {
        return status;
    }

    public void setStatus(InspectionCaseStatus status) {
        this.status = status;
    }

    public String getEvidence() {
        return evidence;
    }

    public void setEvidence(String evidence) {
        this.evidence = evidence;
    }

    public OffsetDateTime getOriginatedAt() {
        return originatedAt;
    }

    public void setOriginatedAt(OffsetDateTime originatedAt) {
        this.originatedAt = originatedAt;
    }

    public OffsetDateTime getDeadlineAt() {
        return deadlineAt;
    }

    public void setDeadlineAt(OffsetDateTime deadlineAt) {
        this.deadlineAt = deadlineAt;
    }

    public String getDedupKey() {
        return dedupKey;
    }

    public void setDedupKey(String dedupKey) {
        this.dedupKey = dedupKey;
    }

    public Weighing getWeighing() {
        return weighing;
    }

    public void setWeighing(Weighing weighing) {
        this.weighing = weighing;
    }

    public TrackingPosition getTrackingPosition() {
        return trackingPosition;
    }

    public void setTrackingPosition(TrackingPosition trackingPosition) {
        this.trackingPosition = trackingPosition;
    }

    public UUID getTripEventId() {
        return tripEventId;
    }

    public void setTripEventId(UUID tripEventId) {
        this.tripEventId = tripEventId;
    }

    public TripEvent getTripEvent() {
        return tripEvent;
    }

    public void setTripEvent(TripEvent tripEvent) {
        this.tripEvent = tripEvent;
        if (tripEvent != null && tripEvent.getId() != null) {
            this.tripEventId = tripEvent.getId();
        }
    }
}
