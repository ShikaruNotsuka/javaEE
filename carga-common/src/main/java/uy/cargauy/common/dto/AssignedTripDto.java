package uy.cargauy.common.dto;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * DTO con la informacion del viaje asignado activamente a un chofer,
 * alineado con el esquema de base de datos y la app movil (carga-mobile).
 */
public class AssignedTripDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long tripId;
    private Long guideId;
    private String status;
    private long version;
    private String origin;
    private String destination;
    private String clientIndustry;
    private BigDecimal cargoVolume;
    private String guideAt;
    private VehicleDto vehicle;

    public AssignedTripDto() {
    }

    public Long getTripId() {
        return tripId;
    }

    public void setTripId(Long tripId) {
        this.tripId = tripId;
    }

    public Long getGuideId() {
        return guideId;
    }

    public void setGuideId(Long guideId) {
        this.guideId = guideId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }

    public String getOrigin() {
        return origin;
    }

    public void setOrigin(String origin) {
        this.origin = origin;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public String getClientIndustry() {
        return clientIndustry;
    }

    public void setClientIndustry(String clientIndustry) {
        this.clientIndustry = clientIndustry;
    }

    public BigDecimal getCargoVolume() {
        return cargoVolume;
    }

    public void setCargoVolume(BigDecimal cargoVolume) {
        this.cargoVolume = cargoVolume;
    }

    public String getGuideAt() {
        return guideAt;
    }

    public void setGuideAt(String guideAt) {
        this.guideAt = guideAt;
    }

    public VehicleDto getVehicle() {
        return vehicle;
    }

    public void setVehicle(VehicleDto vehicle) {
        this.vehicle = vehicle;
    }

    public static class VehicleDto implements Serializable {

        private static final long serialVersionUID = 1L;

        private String licensePlate;
        private String brand;
        private String model;
        private BigDecimal loadCapacity;

        public VehicleDto() {
        }

        public VehicleDto(String licensePlate, String brand, String model, BigDecimal loadCapacity) {
            this.licensePlate = licensePlate;
            this.brand = brand;
            this.model = model;
            this.loadCapacity = loadCapacity;
        }

        public String getLicensePlate() {
            return licensePlate;
        }

        public void setLicensePlate(String licensePlate) {
            this.licensePlate = licensePlate;
        }

        public String getBrand() {
            return brand;
        }

        public void setBrand(String brand) {
            this.brand = brand;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }

        public BigDecimal getLoadCapacity() {
            return loadCapacity;
        }

        public void setLoadCapacity(BigDecimal loadCapacity) {
            this.loadCapacity = loadCapacity;
        }
    }
}
