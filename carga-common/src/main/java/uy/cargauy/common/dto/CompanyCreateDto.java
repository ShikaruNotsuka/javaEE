package uy.cargauy.common.dto;

import java.io.Serializable;

/** CU-20 alta directa: datos de la empresa y cédula del usuario que será su responsable. */
public class CompanyCreateDto implements Serializable {
    private static final long serialVersionUID = 1L;

    private String rut;
    private String legalName;
    private String commercialName;
    private String address;
    private String responsibleNationalId;

    public CompanyCreateDto() {}

    public String getRut() { return rut; }
    public void setRut(String rut) { this.rut = rut; }

    public String getLegalName() { return legalName; }
    public void setLegalName(String legalName) { this.legalName = legalName; }

    public String getCommercialName() { return commercialName; }
    public void setCommercialName(String commercialName) { this.commercialName = commercialName; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getResponsibleNationalId() { return responsibleNationalId; }
    public void setResponsibleNationalId(String responsibleNationalId) { this.responsibleNationalId = responsibleNationalId; }
}
