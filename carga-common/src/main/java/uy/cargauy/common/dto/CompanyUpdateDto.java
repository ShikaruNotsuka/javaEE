package uy.cargauy.common.dto;

import java.io.Serializable;

/** CU-20 modificar empresa: el RUT no se puede cambiar. */
public class CompanyUpdateDto implements Serializable {
    private static final long serialVersionUID = 1L;

    private String legalName;
    private String commercialName;
    private String address;

    public CompanyUpdateDto() {}

    public String getLegalName() { return legalName; }
    public void setLegalName(String legalName) { this.legalName = legalName; }

    public String getCommercialName() { return commercialName; }
    public void setCommercialName(String commercialName) { this.commercialName = commercialName; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
}
