package uy.cargauy.common.dto;

import java.io.Serializable;

public class CompanyApplicationCreateDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private String rut;
    private String legalName;
    private String commercialName;
    private String address;

    public CompanyApplicationCreateDto() {}

    // Getters y Setters
    public String getRut() { return rut; }
    public void setRut(String rut) { this.rut = rut; }

    public String getLegalName() { return legalName; }
    public void setLegalName(String legalName) { this.legalName = legalName; }

    public String getCommercialName() { return commercialName; }
    public void setCommercialName(String commercialName) { this.commercialName = commercialName; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
}
