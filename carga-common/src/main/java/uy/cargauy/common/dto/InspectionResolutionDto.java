package uy.cargauy.common.dto;

import java.io.Serializable;
import java.time.OffsetDateTime;

public class InspectionResolutionDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private Long inspectionCaseId;
    private String status;
    private Long resolvedByUserId;
    private String resolvedByEmail;
    private String resolvedByNationalId;
    private String resolvedByName;
    private String reason;
    private String grounds;
    private OffsetDateTime resolvedAt;

    public InspectionResolutionDto() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getInspectionCaseId() {
        return inspectionCaseId;
    }

    public void setInspectionCaseId(Long inspectionCaseId) {
        this.inspectionCaseId = inspectionCaseId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getResolvedByUserId() {
        return resolvedByUserId;
    }

    public void setResolvedByUserId(Long resolvedByUserId) {
        this.resolvedByUserId = resolvedByUserId;
    }

    public String getResolvedByEmail() {
        return resolvedByEmail;
    }

    public void setResolvedByEmail(String resolvedByEmail) {
        this.resolvedByEmail = resolvedByEmail;
    }

    public String getResolvedByNationalId() {
        return resolvedByNationalId;
    }

    public void setResolvedByNationalId(String resolvedByNationalId) {
        this.resolvedByNationalId = resolvedByNationalId;
    }

    public String getResolvedByName() {
        return resolvedByName;
    }

    public void setResolvedByName(String resolvedByName) {
        this.resolvedByName = resolvedByName;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }

    public String getGrounds() {
        return grounds;
    }

    public void setGrounds(String grounds) {
        this.grounds = grounds;
    }

    public OffsetDateTime getResolvedAt() {
        return resolvedAt;
    }

    public void setResolvedAt(OffsetDateTime resolvedAt) {
        this.resolvedAt = resolvedAt;
    }
}
