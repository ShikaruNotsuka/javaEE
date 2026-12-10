package uy.cargauy.common.dto;

import java.io.Serializable;

public class DriverLinkDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private String document;
    private String nationalId;

    public DriverLinkDto() {
    }

    public String getDocument() {
        return document != null && !document.isBlank() ? document : nationalId;
    }

    public void setDocument(String document) {
        this.document = document;
    }

    public String getNationalId() {
        return nationalId != null && !nationalId.isBlank() ? nationalId : document;
    }

    public void setNationalId(String nationalId) {
        this.nationalId = nationalId;
    }
}
