package uy.cargauy.common.dto;

import java.io.Serializable;

public class InspectionCaseResolveDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private String reason;

    public InspectionCaseResolveDto() {
    }

    public InspectionCaseResolveDto(String reason) {
        this.reason = reason;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
