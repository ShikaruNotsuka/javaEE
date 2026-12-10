package uy.cargauy.common.dto;

import java.io.Serializable;
import java.time.OffsetDateTime;

public class InspectionCaseActionDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private Long inspectionCaseId;
    private Long performedByUserId;
    private String performedByEmail;
    private String action;
    private String grounds;
    private OffsetDateTime performedAt;

    public InspectionCaseActionDto() {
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

    public Long getPerformedByUserId() {
        return performedByUserId;
    }

    public void setPerformedByUserId(Long performedByUserId) {
        this.performedByUserId = performedByUserId;
    }

    public String getPerformedByEmail() {
        return performedByEmail;
    }

    public void setPerformedByEmail(String performedByEmail) {
        this.performedByEmail = performedByEmail;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getGrounds() {
        return grounds;
    }

    public void setGrounds(String grounds) {
        this.grounds = grounds;
    }

    public OffsetDateTime getPerformedAt() {
        return performedAt;
    }

    public void setPerformedAt(OffsetDateTime performedAt) {
        this.performedAt = performedAt;
    }
}
