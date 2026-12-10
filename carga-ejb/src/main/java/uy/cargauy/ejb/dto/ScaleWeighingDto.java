package uy.cargauy.ejb.dto;

import java.time.Instant;
import java.util.List;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class ScaleWeighingDto {
    private Long peripheralNodeId;
    private String nodeType;
    private String tollName;
    private String licensePlate; 
    private String recordedAt; // ej: "2026-10-31T10:15:30Z"
    private Double recordedWeight;
    private List<Double> axleWeightsKg;

    public ScaleWeighingDto() {}

    public Long getPeripheralNodeId() { return peripheralNodeId; }
    public void setPeripheralNodeId(Long peripheralNodeId) { this.peripheralNodeId = peripheralNodeId; }

    public String getNodeType() { return nodeType; }
    public void setNodeType(String nodeType) { this.nodeType = nodeType; }

    public String getTollName() { return tollName; }
    public void setTollName(String tollName) { this.tollName = tollName; }
	
	public String getLicensePlate() { return licensePlate; } // <--- GETTER
    public void setLicensePlate(String licensePlate) { this.licensePlate = licensePlate; } // <--- SETTER

    public String getRecordedAt() { return recordedAt; }
    public void setRecordedAt(String recordedAt) { this.recordedAt = recordedAt; }

    public Double getRecordedWeight() { return recordedWeight; }
    public void setRecordedWeight(Double recordedWeight) { this.recordedWeight = recordedWeight; }

    public List<Double> getAxleWeightsKg() { return axleWeightsKg; }
    public void setAxleWeightsKg(List<Double> axleWeightsKg) { this.axleWeightsKg = axleWeightsKg; }
}
