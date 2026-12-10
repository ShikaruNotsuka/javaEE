package uy.cargauy.common.dto;

import java.io.Serializable;
import java.time.OffsetDateTime;

public class CompanyApplicationDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String rut;
    private String legalName;
    private String commercialName;
    private String address;
    private String status;
    private Long applicantUserId;
    private String applicantEmail;
    private String applicantNationalId;
    private OffsetDateTime createdAt;
    private String rejectionReason;
    private OffsetDateTime resolvedAt;

    public CompanyApplicationDto() {}

    // Getters y Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getRut() { return rut; }
    public void setRut(String rut) { this.rut = rut; }

    public String getLegalName() { return legalName; }
    public void setLegalName(String legalName) { this.legalName = legalName; }

    public String getCommercialName() { return commercialName; }
    public void setCommercialName(String commercialName) { this.commercialName = commercialName; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public Long getApplicantUserId() { return applicantUserId; }
    public void setApplicantUserId(Long applicantUserId) { this.applicantUserId = applicantUserId; }

    public String getApplicantEmail() { return applicantEmail; }
    public void setApplicantEmail(String applicantEmail) { this.applicantEmail = applicantEmail; }

    public String getApplicantNationalId() { return applicantNationalId; }
    public void setApplicantNationalId(String applicantNationalId) { this.applicantNationalId = applicantNationalId; }

    public OffsetDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(OffsetDateTime createdAt) { this.createdAt = createdAt; }

    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }

    public OffsetDateTime getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(OffsetDateTime resolvedAt) { this.resolvedAt = resolvedAt; }
}
