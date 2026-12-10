package uy.cargauy.common.dto;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

public class AuthorityDashboardDto {

    private long enabledCompanies;
    private long enabledVehicles;
    private long totalDetected;
    private long totalConfirmed;
    private double confirmationRate;
    private List<TripsByMonth> tripsByMonth = new ArrayList<>();
    private List<CargoByIndustry> cargoByIndustry = new ArrayList<>();
    private List<InfractionsByType> infractionsByType = new ArrayList<>();

    public long getEnabledCompanies() {
        return enabledCompanies;
    }

    public void setEnabledCompanies(long enabledCompanies) {
        this.enabledCompanies = enabledCompanies;
    }

    public long getEnabledVehicles() {
        return enabledVehicles;
    }

    public void setEnabledVehicles(long enabledVehicles) {
        this.enabledVehicles = enabledVehicles;
    }

    public long getTotalDetected() {
        return totalDetected;
    }

    public void setTotalDetected(long totalDetected) {
        this.totalDetected = totalDetected;
    }

    public long getTotalConfirmed() {
        return totalConfirmed;
    }

    public void setTotalConfirmed(long totalConfirmed) {
        this.totalConfirmed = totalConfirmed;
    }

    public double getConfirmationRate() {
        return confirmationRate;
    }

    public void setConfirmationRate(double confirmationRate) {
        this.confirmationRate = confirmationRate;
    }

    public List<TripsByMonth> getTripsByMonth() {
        return tripsByMonth;
    }

    public void setTripsByMonth(List<TripsByMonth> tripsByMonth) {
        this.tripsByMonth = tripsByMonth;
    }

    public List<CargoByIndustry> getCargoByIndustry() {
        return cargoByIndustry;
    }

    public void setCargoByIndustry(List<CargoByIndustry> cargoByIndustry) {
        this.cargoByIndustry = cargoByIndustry;
    }

    public List<InfractionsByType> getInfractionsByType() {
        return infractionsByType;
    }

    public void setInfractionsByType(List<InfractionsByType> infractionsByType) {
        this.infractionsByType = infractionsByType;
    }

    public static class TripsByMonth {
        private String period;
        private long trips;

        public TripsByMonth() {
        }

        public TripsByMonth(String period, long trips) {
            this.period = period;
            this.trips = trips;
        }

        public String getPeriod() {
            return period;
        }

        public void setPeriod(String period) {
            this.period = period;
        }

        public long getTrips() {
            return trips;
        }

        public void setTrips(long trips) {
            this.trips = trips;
        }
    }

    public static class CargoByIndustry {
        private String industry;
        private BigDecimal volume;

        public CargoByIndustry() {
        }

        public CargoByIndustry(String industry, BigDecimal volume) {
            this.industry = industry;
            this.volume = volume;
        }

        public String getIndustry() {
            return industry;
        }

        public void setIndustry(String industry) {
            this.industry = industry;
        }

        public BigDecimal getVolume() {
            return volume;
        }

        public void setVolume(BigDecimal volume) {
            this.volume = volume;
        }
    }

    public static class InfractionsByType {
        private String type;
        private long detected;
        private long confirmed;

        public InfractionsByType() {
        }

        public InfractionsByType(String type, long detected, long confirmed) {
            this.type = type;
            this.detected = detected;
            this.confirmed = confirmed;
        }

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public long getDetected() {
            return detected;
        }

        public void setDetected(long detected) {
            this.detected = detected;
        }

        public long getConfirmed() {
            return confirmed;
        }

        public void setConfirmed(long confirmed) {
            this.confirmed = confirmed;
        }
    }
}
