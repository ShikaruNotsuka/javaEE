package uy.cargauy.common.dto;

import java.io.Serializable;
import java.math.BigDecimal;

public class TripCreateDto implements Serializable {
	
    private static final long serialVersionUID = 1L;
    
    private String origin;
    private String destination;
    private String clientIndustry;
    private BigDecimal cargoVolume;
    private String guideAt;
    private Long vehicleId;
    private Long driverId;
    
    public TripCreateDto() {
    }
    
    public void setOrigin(String origin) {this.origin = origin;}
    public String getOrigin() {return this.origin;}
    
    public void setDestination(String destination) {this.destination = destination;}
    public String getDestination() {return this.destination;}
    
    public void setClientIndustry(String clientIndustry) {this.clientIndustry = clientIndustry;}
    public String getClientIndustry() {return this.clientIndustry;}
    
    public void setCargoVolume(BigDecimal cargoVolume) {this.cargoVolume = cargoVolume;}
    public BigDecimal getCargoVolume() {return this.cargoVolume;}

    public void setGuideAt(String guideAt) {this.guideAt = guideAt;}
    public String getGuideAt() {return this.guideAt;}
    
    public void setVehicleId(Long vehicleId) {this.vehicleId = vehicleId;}
    public Long getVehicleId() {return this.vehicleId;}
    
    public void setDriverId(Long driverId) {this.driverId = driverId;}
    public Long getDriverId() {return this.driverId;}
}