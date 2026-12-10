package uy.cargauy.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.NamedQueries;
import jakarta.persistence.NamedQuery;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(
    name = "weighing",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_weighing_idempotency",
            columnNames = {"license_plate", "peripheral_node_id", "recorded_at"}
        )
    }
)
@NamedQueries({
    @NamedQuery(
        name = "Weighing.findByLicensePlateAndDate",
        query = "SELECT w FROM Weighing w WHERE w.licensePlate = :licensePlate AND w.recordedAt >= :startDate AND w.recordedAt < :endDate"
    )
})
public class Weighing implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "peripheral_node_id", nullable = false)
    private Long peripheralNodeId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "peripheral_node_id", insertable = false, updatable = false)
    private PeripheralNode peripheralNode;

    @Column(name = "license_plate", nullable = false, length = 20)
    private String licensePlate;

    @Column(name = "vehicle_id")
    private Long vehicleId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vehicle_id", insertable = false, updatable = false)
    private Vehicle vehicle;

    @Column(name = "trip_id")
    private Long tripId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "trip_id", insertable = false, updatable = false)
    private Trip trip;

    @Column(name = "toll_name", length = 160)
    private String tollName;

    @Column(name = "recorded_weight", nullable = false, precision = 12, scale = 2)
    private BigDecimal recordedWeight;

    @Column(name = "recorded_at", nullable = false)
    private OffsetDateTime recordedAt;

    public Weighing() {
    }

    public Weighing(
            Long peripheralNodeId,
            String licensePlate,
            String tollName,
            Double recordedWeight,
            Instant recordedAt) {
        this.peripheralNodeId = peripheralNodeId;
        this.licensePlate = licensePlate;
        this.tollName = tollName;
        this.recordedWeight = recordedWeight != null ? BigDecimal.valueOf(recordedWeight) : null;
        this.recordedAt = recordedAt != null ? recordedAt.atOffset(ZoneOffset.UTC) : null;
    }

    @PrePersist
    private void beforeInsert() {
        if (recordedAt == null) {
            recordedAt = OffsetDateTime.now();
        }
        if (licensePlate == null && vehicle != null && vehicle.getLicensePlate() != null) {
            licensePlate = vehicle.getLicensePlate();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getPeripheralNodeId() {
        return peripheralNodeId;
    }

    public void setPeripheralNodeId(Long peripheralNodeId) {
        this.peripheralNodeId = peripheralNodeId;
    }

    public PeripheralNode getPeripheralNode() {
        return peripheralNode;
    }

    public void setPeripheralNode(PeripheralNode peripheralNode) {
        this.peripheralNode = peripheralNode;
        if (peripheralNode != null && peripheralNode.getId() != null) {
            this.peripheralNodeId = peripheralNode.getId();
        }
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

    public Vehicle getVehicle() {
        return vehicle;
    }

    public void setVehicle(Vehicle vehicle) {
        this.vehicle = vehicle;
        if (vehicle != null) {
            if (vehicle.getId() != null) {
                this.vehicleId = vehicle.getId();
            }
            if (this.licensePlate == null && vehicle.getLicensePlate() != null) {
                this.licensePlate = vehicle.getLicensePlate();
            }
        }
    }

    public Long getTripId() {
        return tripId;
    }

    public void setTripId(Long tripId) {
        this.tripId = tripId;
    }

    public Trip getTrip() {
        return trip;
    }

    public void setTrip(Trip trip) {
        this.trip = trip;
        if (trip != null && trip.getId() != null) {
            this.tripId = trip.getId();
        }
    }

    public String getTollName() {
        return tollName;
    }

    public void setTollName(String tollName) {
        this.tollName = tollName;
    }

    public BigDecimal getRecordedWeight() {
        return recordedWeight;
    }

    public void setRecordedWeight(BigDecimal recordedWeight) {
        this.recordedWeight = recordedWeight;
    }

    public void setRecordedWeight(Double recordedWeight) {
        this.recordedWeight = recordedWeight != null ? BigDecimal.valueOf(recordedWeight) : null;
    }

    public OffsetDateTime getRecordedAt() {
        return recordedAt;
    }

    public void setRecordedAt(OffsetDateTime recordedAt) {
        this.recordedAt = recordedAt;
    }

    public void setRecordedAt(Instant recordedAt) {
        this.recordedAt = recordedAt != null ? recordedAt.atOffset(ZoneOffset.UTC) : null;
    }
}
