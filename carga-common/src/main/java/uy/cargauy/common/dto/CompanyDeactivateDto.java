package uy.cargauy.common.dto;

import java.io.Serializable;

/** CU-20 dar de baja una empresa (baja lógica): el motivo es obligatorio. */
public class CompanyDeactivateDto implements Serializable {
    private static final long serialVersionUID = 1L;

    private String reason;

    public CompanyDeactivateDto() {}

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
}
