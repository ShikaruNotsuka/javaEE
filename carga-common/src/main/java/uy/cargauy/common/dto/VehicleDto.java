package uy.cargauy.common.dto;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Vehiculo tal como viaja en la API /api/empresa/vehiculos.
 * Los nombres coinciden con lo que espera el front (vehiculos.js).
 * Las fechas van como texto "AAAA-MM-DD".
 */
public class VehicleDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private String plate;
    private String brand;
    private String model;
    private BigDecimal weight;
    private BigDecimal capacity;
    private String permit;
    private String itvExpiresOn;
    private String permitStartOn;
    private String permitExpiresOn;

    public VehicleDto() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getPlate() { return plate; }
    public void setPlate(String plate) { this.plate = plate; }

    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }

    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }

    public BigDecimal getWeight() { return weight; }
    public void setWeight(BigDecimal weight) { this.weight = weight; }

    public BigDecimal getCapacity() { return capacity; }
    public void setCapacity(BigDecimal capacity) { this.capacity = capacity; }

    public String getPermit() { return permit; }
    public void setPermit(String permit) { this.permit = permit; }

    public String getItvExpiresOn() { return itvExpiresOn; }
    public void setItvExpiresOn(String itvExpiresOn) { this.itvExpiresOn = itvExpiresOn; }
    
    public String getPermitStartOn() { return permitStartOn; }
    public void setPermitStartOn(String permitStartOn) { this.permitStartOn = permitStartOn; }

    public String getPermitExpiresOn() { return permitExpiresOn; }
    public void setPermitExpiresOn(String permitExpiresOn) { this.permitExpiresOn = permitExpiresOn; }
}