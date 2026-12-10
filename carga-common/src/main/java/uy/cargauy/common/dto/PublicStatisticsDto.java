package uy.cargauy.common.dto;

import jakarta.json.bind.annotation.JsonbNillable;
import java.util.List;

public final class PublicStatisticsDto {
    private final int minimumCompanyCount;
    private final String snapshotDate;
    private final int year;
    private final Aggregate enabledCompanies;
    private final Aggregate enabledVehicles;
    private final List<MonthlyAggregate> completedTrips;

    public PublicStatisticsDto(int minimumCompanyCount, String snapshotDate, int year,
            Aggregate enabledCompanies, Aggregate enabledVehicles, List<MonthlyAggregate> completedTrips) {
        this.minimumCompanyCount = minimumCompanyCount;
        this.snapshotDate = snapshotDate;
        this.year = year;
        this.enabledCompanies = enabledCompanies;
        this.enabledVehicles = enabledVehicles;
        this.completedTrips = List.copyOf(completedTrips);
    }

    public int getMinimumCompanyCount() { return minimumCompanyCount; }
    public String getSnapshotDate() { return snapshotDate; }
    public int getYear() { return year; }
    public Aggregate getEnabledCompanies() { return enabledCompanies; }
    public Aggregate getEnabledVehicles() { return enabledVehicles; }
    public List<MonthlyAggregate> getCompletedTrips() { return completedTrips; }

    @JsonbNillable
    public static class Aggregate {
        private final Long count;
        private final boolean suppressed;

        public Aggregate(Long count, boolean suppressed) {
            this.count = count;
            this.suppressed = suppressed;
        }

        public Long getCount() { return count; }
        public boolean isSuppressed() { return suppressed; }
    }

    @JsonbNillable
    public static final class MonthlyAggregate extends Aggregate {
        private final String period;

        public MonthlyAggregate(String period, Long count, boolean suppressed) {
            super(count, suppressed);
            this.period = period;
        }

        public String getPeriod() { return period; }
    }
}
