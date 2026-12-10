package uy.cargauy.ejb.dto;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public class ScaleResponseDto {
    private String licensePlate;
    private String date;
    private String unit;
    private List<ScaleWeighingDto> weighings;

    public ScaleResponseDto() {}

    public String getLicensePlate() { return licensePlate; }
    public void setLicensePlate(String licensePlate) { this.licensePlate = licensePlate; }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public List<ScaleWeighingDto> getWeighings() { return weighings; }
    public void setWeighings(List<ScaleWeighingDto> weighings) { this.weighings = weighings; }
}
