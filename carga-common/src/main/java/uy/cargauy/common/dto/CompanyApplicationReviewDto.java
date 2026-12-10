package uy.cargauy.common.dto;

import java.io.Serializable;

public class CompanyApplicationReviewDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private String status; // APPROVED o REJECTED
    private String rejectionReason; // Obligatorio si es REJECTED

    public CompanyApplicationReviewDto() {}

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
}
