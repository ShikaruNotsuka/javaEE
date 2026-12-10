package uy.cargauy.common.dto;

import java.io.Serializable;

public class InspectionVehicleDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private Long companyId;
    private String companyName;
    private String licensePlate;
    private String vehicleStatus;
    private String permitStartOn;
    private String permitExpiresOn;
    private String itvExpiresOn;
    private boolean itvValid;
    private long openCaseCount;

    public InspectionVehicleDto() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getCompanyId() { return companyId; }
    public void setCompanyId(Long companyId) { this.companyId = companyId; }

    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }

    public String getLicensePlate() { return licensePlate; }
    public void setLicensePlate(String licensePlate) { this.licensePlate = licensePlate; }

    public String getVehicleStatus() { return vehicleStatus; }
    public void setVehicleStatus(String vehicleStatus) { this.vehicleStatus = vehicleStatus; }

    public String getPermitStartOn() { return permitStartOn; }
    public void setPermitStartOn(String permitStartOn) { this.permitStartOn = permitStartOn; }

    public String getPermitExpiresOn() { return permitExpiresOn; }
    public void setPermitExpiresOn(String permitExpiresOn) { this.permitExpiresOn = permitExpiresOn; }

    public String getItvExpiresOn() { return itvExpiresOn; }
    public void setItvExpiresOn(String itvExpiresOn) { this.itvExpiresOn = itvExpiresOn; }

    public boolean isItvValid() { return itvValid; }
    public void setItvValid(boolean itvValid) { this.itvValid = itvValid; }

    public long getOpenCaseCount() { return openCaseCount; }
    public void setOpenCaseCount(long openCaseCount) { this.openCaseCount = openCaseCount; }
}
