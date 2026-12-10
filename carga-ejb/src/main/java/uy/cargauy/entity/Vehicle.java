package uy.cargauy.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Entity
@Table(name = "vehicle")
public class Vehicle implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id", insertable = false, updatable = false)
    private Company company;

    @Column(name = "license_plate", nullable = false, unique = true, length = 20)
    private String licensePlate;

    @Column(name = "brand", nullable = false, length = 80)
    private String brand;

    @Column(name = "model", nullable = false, length = 100)
    private String model;

    @Column(name = "weight", nullable = false, precision = 12, scale = 2)
    private BigDecimal weight;

    @Column(name = "load_capacity", nullable = false, precision = 12, scale = 2)
    private BigDecimal loadCapacity;

    @Column(name = "permit_number", nullable = false, length = 100)
    private String permitNumber;

    @Column(name = "itv_expiration_at", nullable = false)
    private OffsetDateTime itvExpirationAt;

    @Column(name = "permit_start_at", nullable = false)
    private OffsetDateTime permitStartAt;

    @Column(name = "permit_expiration_at", nullable = false)
    private OffsetDateTime permitExpirationAt;

    public Vehicle() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getCompanyId() {
        return companyId;
    }

    public void setCompanyId(Long companyId) {
        this.companyId = companyId;
    }

    public Company getCompany() {
        return company;
    }

    public void setCompany(Company company) {
        this.company = company;
        if (company != null && company.getId() != null) {
            this.companyId = company.getId();
        }
    }

    public String getLicensePlate() {
        return licensePlate;
    }

    public void setLicensePlate(String licensePlate) {
        this.licensePlate = licensePlate;
    }

    public String getBrand() {
        return brand;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public BigDecimal getWeight() {
        return weight;
    }

    public void setWeight(BigDecimal weight) {
        this.weight = weight;
    }

    public BigDecimal getLoadCapacity() {
        return loadCapacity;
    }

    public void setLoadCapacity(BigDecimal loadCapacity) {
        this.loadCapacity = loadCapacity;
    }

    public String getPermitNumber() {
        return permitNumber;
    }

    public void setPermitNumber(String permitNumber) {
        this.permitNumber = permitNumber;
    }

    public OffsetDateTime getItvExpirationAt() {
        return itvExpirationAt;
    }

    public void setItvExpirationAt(OffsetDateTime itvExpirationAt) {
        this.itvExpirationAt = itvExpirationAt;
    }

    public OffsetDateTime getPermitStartAt() {
        return permitStartAt;
    }

    public void setPermitStartAt(OffsetDateTime permitStartAt) {
        this.permitStartAt = permitStartAt;
    }

    public OffsetDateTime getPermitExpirationAt() {
        return permitExpirationAt;
    }

    public void setPermitExpirationAt(OffsetDateTime permitExpirationAt) {
        this.permitExpirationAt = permitExpirationAt;
    }
}
