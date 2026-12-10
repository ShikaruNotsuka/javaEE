package uy.cargauy.common.dto;

import java.math.BigDecimal;
import java.util.List;

/** Explicit projections for the official's monitoring view; no JPA entities escape. */
public record MonitoringTripDto(Long id, String status, Company company, Vehicle vehicle,
        Guide guide, String startedAt, String finishedAt) {
    public record Company(Long id, String tradeName, String registrationNumber, boolean active) {}
    public record Vehicle(Long id, String licensePlate) {}
    public record Guide(Long id, String origin, String destination, String clientIndustry,
            BigDecimal cargoVolume, String guideAt) {}
    public record Page(List<MonitoringTripDto> items, int page, int size, long total) {
        public Page { items = List.copyOf(items); }
    }
    public record Detail(MonitoringTripDto trip, List<Event> events, List<Weighing> weighings,
            Position lastPosition, List<InspectionCase> cases) {
        public Detail {
            events = List.copyOf(events);
            weighings = List.copyOf(weighings);
            cases = List.copyOf(cases);
        }
    }
    public record Event(String id, String type, String eventAt, BigDecimal volume,
            String description, String photoUrl) {}
    public record Weighing(Long id, Long nodeId, String nodeName, String tollName,
            BigDecimal recordedWeight, String recordedAt) {}
    public record Position(Long id, Long nodeId, String nodeName, Double latitude,
            Double longitude, String recordedAt) {}
    public record InspectionCase(Long id, String caseType, String status, String evidence,
            String originatedAt, String deadlineAt) {}
}
