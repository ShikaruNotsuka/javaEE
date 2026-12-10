package uy.cargauy.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "trip")
public class Trip implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "guide_id", nullable = false, unique = true)
    private Guide guide;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false)
    private Vehicle vehicle;

    @Column(name = "managed_by_user_id", nullable = false)
    private Long managedByUserId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "managed_by_user_id", insertable = false, updatable = false)
    private AppUser managedByUser;

    @Column(name = "driver_user_id", nullable = false)
    private Long driverUserId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "driver_user_id", insertable = false, updatable = false)
    private AppUser driverUser;

    @Transient
    private String status = TripStatus.ASSIGNED.name();

    @Transient
    private OffsetDateTime updatedAt;

    @Transient
    private Integer version = 1;

    public Trip() {
    }

    public String getOrigin() {
        return guide != null ? guide.getOrigin() : null;
    }

    public String getDestination() {
        return guide != null ? guide.getDestination() : null;
    }

    public String getClientIndustry() {
        return guide != null ? guide.getClientIndustry() : null;
    }

    public BigDecimal getCargoVolume() {
        return guide != null ? guide.getCargoVolume() : null;
    }

    public OffsetDateTime getGuideAt() {
        return guide != null ? guide.getGuideAt() : null;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Guide getGuide() {
        return guide;
    }

    public void setGuide(Guide guide) {
        this.guide = guide;
    }

    public Vehicle getVehicle() {
        return vehicle;
    }

    public void setVehicle(Vehicle vehicle) {
        this.vehicle = vehicle;
    }

    public Long getManagedByUserId() {
        return managedByUserId;
    }

    public void setManagedByUserId(Long managedByUserId) {
        this.managedByUserId = managedByUserId;
    }

    public AppUser getManagedByUser() {
        return managedByUser;
    }

    public void setManagedByUser(AppUser managedByUser) {
        this.managedByUser = managedByUser;
        if (managedByUser != null && managedByUser.getId() != null) {
            this.managedByUserId = managedByUser.getId();
        }
    }

    public Long getDriverUserId() {
        return driverUserId;
    }

    public void setDriverUserId(Long driverUserId) {
        this.driverUserId = driverUserId;
    }

    public AppUser getDriverUser() {
        return driverUser;
    }

    public void setDriverUser(AppUser driverUser) {
        this.driverUser = driverUser;
        if (driverUser != null && driverUser.getId() != null) {
            this.driverUserId = driverUser.getId();
        }
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public TripStatus getStatusEnum() {
        return status != null ? TripStatus.valueOf(status) : null;
    }

    public void setStatus(TripStatus status) {
        this.status = status != null ? status.name() : null;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(OffsetDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }
}
