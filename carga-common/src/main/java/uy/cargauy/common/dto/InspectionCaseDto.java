package uy.cargauy.common.dto;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public class InspectionCaseDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;
    private Long vehicleId;
    private String licensePlate;
    private Long companyId;
    private String companyName;
    private Long tripId;
    private String caseType;
    private String status;
    private String evidence;
    private String dedupKey;
    private Long weighingId;
    private Long trackingPositionId;
    private UUID tripEventId;
    private OffsetDateTime originatedAt;
    private OffsetDateTime deadlineAt;
    private String defenseContent;
    private OffsetDateTime defenseSubmittedAt;
    private InspectionResolutionDto resolution;
    private VehicleDetail vehicle;
    private CompanyDetail company;
    private TripDetail trip;
    private WeighingEvidence weighing;
    private TrackingEvidence trackingPosition;
    private TripEventEvidence tripEvent;
    private List<InspectionCaseActionDto> actions;

    public InspectionCaseDto() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(Long vehicleId) {
        this.vehicleId = vehicleId;
    }

    public String getLicensePlate() {
        return licensePlate;
    }

    public void setLicensePlate(String licensePlate) {
        this.licensePlate = licensePlate;
    }

    public Long getCompanyId() {
        return companyId;
    }

    public void setCompanyId(Long companyId) {
        this.companyId = companyId;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public Long getTripId() {
        return tripId;
    }

    public void setTripId(Long tripId) {
        this.tripId = tripId;
    }

    public String getCaseType() {
        return caseType;
    }

    public void setCaseType(String caseType) {
        this.caseType = caseType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getEvidence() {
        return evidence;
    }

    public void setEvidence(String evidence) {
        this.evidence = evidence;
    }

    public String getDedupKey() {
        return dedupKey;
    }

    public void setDedupKey(String dedupKey) {
        this.dedupKey = dedupKey;
    }

    public Long getWeighingId() {
        return weighingId;
    }

    public void setWeighingId(Long weighingId) {
        this.weighingId = weighingId;
    }

    public Long getTrackingPositionId() {
        return trackingPositionId;
    }

    public void setTrackingPositionId(Long trackingPositionId) {
        this.trackingPositionId = trackingPositionId;
    }

    public UUID getTripEventId() {
        return tripEventId;
    }

    public void setTripEventId(UUID tripEventId) {
        this.tripEventId = tripEventId;
    }

    public OffsetDateTime getOriginatedAt() {
        return originatedAt;
    }

    public void setOriginatedAt(OffsetDateTime originatedAt) {
        this.originatedAt = originatedAt;
    }

    public OffsetDateTime getDeadlineAt() {
        return deadlineAt;
    }

    public void setDeadlineAt(OffsetDateTime deadlineAt) {
        this.deadlineAt = deadlineAt;
    }

    public String getDefenseContent() { return defenseContent; }

    public void setDefenseContent(String content) { this.defenseContent = content; }

    public OffsetDateTime getDefenseSubmittedAt() { return defenseSubmittedAt; }

    public void setDefenseSubmittedAt(OffsetDateTime submittedAt) { this.defenseSubmittedAt = submittedAt; }

    public InspectionResolutionDto getResolution() {
        return resolution;
    }

    public void setResolution(InspectionResolutionDto resolution) {
        this.resolution = resolution;
    }

    public VehicleDetail getVehicle() {
        return vehicle;
    }

    public void setVehicle(VehicleDetail vehicle) {
        this.vehicle = vehicle;
    }

    public CompanyDetail getCompany() {
        return company;
    }

    public void setCompany(CompanyDetail company) {
        this.company = company;
    }

    public TripDetail getTrip() {
        return trip;
    }

    public void setTrip(TripDetail trip) {
        this.trip = trip;
    }

    public WeighingEvidence getWeighing() {
        return weighing;
    }

    public void setWeighing(WeighingEvidence weighing) {
        this.weighing = weighing;
    }

    public TrackingEvidence getTrackingPosition() {
        return trackingPosition;
    }

    public void setTrackingPosition(TrackingEvidence trackingPosition) {
        this.trackingPosition = trackingPosition;
    }

    public TripEventEvidence getTripEvent() {
        return tripEvent;
    }

    public void setTripEvent(TripEventEvidence tripEvent) {
        this.tripEvent = tripEvent;
    }

    public List<InspectionCaseActionDto> getActions() {
        return actions;
    }

    public void setActions(List<InspectionCaseActionDto> actions) {
        this.actions = actions;
    }

    public static class VehicleDetail implements Serializable {
        private static final long serialVersionUID = 1L;

        private Long id;
        private Long companyId;
        private String licensePlate;
        private String brand;
        private String model;
        private BigDecimal weight;
        private BigDecimal loadCapacity;
        private String permitNumber;
        private OffsetDateTime permitStartAt;
        private OffsetDateTime permitExpirationAt;
        private OffsetDateTime itvExpirationAt;

        public VehicleDetail() {
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public Long getCompanyId() {
            return companyId;
        }

        public void setCompanyId(Long companyId) {
            this.companyId = companyId;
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

        public BigDecimal getWeight() {
            return weight;
        }

        public void setWeight(BigDecimal weight) {
            this.weight = weight;
        }

        public BigDecimal getLoadCapacity() {
            return loadCapacity;
        }

        public void setLoadCapacity(BigDecimal loadCapacity) {
            this.loadCapacity = loadCapacity;
        }

        public String getPermitNumber() {
            return permitNumber;
        }

        public void setPermitNumber(String permitNumber) {
            this.permitNumber = permitNumber;
        }

        public OffsetDateTime getPermitStartAt() {
            return permitStartAt;
        }

        public void setPermitStartAt(OffsetDateTime permitStartAt) {
            this.permitStartAt = permitStartAt;
        }

        public OffsetDateTime getPermitExpirationAt() {
            return permitExpirationAt;
        }

        public void setPermitExpirationAt(OffsetDateTime permitExpirationAt) {
            this.permitExpirationAt = permitExpirationAt;
        }

        public OffsetDateTime getItvExpirationAt() {
            return itvExpirationAt;
        }

        public void setItvExpirationAt(OffsetDateTime itvExpirationAt) {
            this.itvExpirationAt = itvExpirationAt;
        }
    }

    public static class CompanyDetail implements Serializable {
        private static final long serialVersionUID = 1L;

        private Long id;
        private String registrationNumber;
        private String legalName;
        private String tradeName;
        private String address;
        private boolean active;

        public CompanyDetail() {
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public String getRegistrationNumber() {
            return registrationNumber;
        }

        public void setRegistrationNumber(String registrationNumber) {
            this.registrationNumber = registrationNumber;
        }

        public String getLegalName() {
            return legalName;
        }

        public void setLegalName(String legalName) {
            this.legalName = legalName;
        }

        public String getTradeName() {
            return tradeName;
        }

        public void setTradeName(String tradeName) {
            this.tradeName = tradeName;
        }

        public String getAddress() {
            return address;
        }

        public void setAddress(String address) {
            this.address = address;
        }

        public boolean isActive() {
            return active;
        }

        public void setActive(boolean active) {
            this.active = active;
        }
    }

    public static class TripDetail implements Serializable {
        private static final long serialVersionUID = 1L;

        private Long id;
        private Long guideId;
        private String status;
        private String origin;
        private String destination;
        private String clientIndustry;
        private BigDecimal cargoVolume;
        private OffsetDateTime guideAt;
        private Long driverUserId;
        private Double originLat;
        private Double originLon;
        private Double destinationLat;
        private Double destinationLon;
        private String routePolyline;
        private List<TrackingEvidence> positionsHistory;

        public TripDetail() {
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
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

        public OffsetDateTime getGuideAt() {
            return guideAt;
        }

        public void setGuideAt(OffsetDateTime guideAt) {
            this.guideAt = guideAt;
        }

        public Long getDriverUserId() {
            return driverUserId;
        }

        public void setDriverUserId(Long driverUserId) {
            this.driverUserId = driverUserId;
        }

        public Double getOriginLat() {
            return originLat;
        }

        public void setOriginLat(Double originLat) {
            this.originLat = originLat;
        }

        public Double getOriginLon() {
            return originLon;
        }

        public void setOriginLon(Double originLon) {
            this.originLon = originLon;
        }

        public Double getDestinationLat() {
            return destinationLat;
        }

        public void setDestinationLat(Double destinationLat) {
            this.destinationLat = destinationLat;
        }

        public Double getDestinationLon() {
            return destinationLon;
        }

        public void setDestinationLon(Double destinationLon) {
            this.destinationLon = destinationLon;
        }

        public String getRoutePolyline() {
            return routePolyline;
        }

        public void setRoutePolyline(String routePolyline) {
            this.routePolyline = routePolyline;
        }

        public List<TrackingEvidence> getPositionsHistory() {
            return positionsHistory;
        }

        public void setPositionsHistory(List<TrackingEvidence> positionsHistory) {
            this.positionsHistory = positionsHistory;
        }
    }

    public static class WeighingEvidence implements Serializable {
        private static final long serialVersionUID = 1L;

        private Long id;
        private Long peripheralNodeId;
        private String nodeName;
        private String licensePlate;
        private String tollName;
        private BigDecimal recordedWeight;
        private OffsetDateTime recordedAt;

        public WeighingEvidence() {
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public Long getPeripheralNodeId() {
            return peripheralNodeId;
        }

        public void setPeripheralNodeId(Long peripheralNodeId) {
            this.peripheralNodeId = peripheralNodeId;
        }

        public String getNodeName() {
            return nodeName;
        }

        public void setNodeName(String nodeName) {
            this.nodeName = nodeName;
        }

        public String getLicensePlate() {
            return licensePlate;
        }

        public void setLicensePlate(String licensePlate) {
            this.licensePlate = licensePlate;
        }

        public String getTollName() {
            return tollName;
        }

        public void setTollName(String tollName) {
            this.tollName = tollName;
        }

        public BigDecimal getRecordedWeight() {
            return recordedWeight;
        }

        public void setRecordedWeight(BigDecimal recordedWeight) {
            this.recordedWeight = recordedWeight;
        }

        public OffsetDateTime getRecordedAt() {
            return recordedAt;
        }

        public void setRecordedAt(OffsetDateTime recordedAt) {
            this.recordedAt = recordedAt;
        }
    }

    public static class TrackingEvidence implements Serializable {
        private static final long serialVersionUID = 1L;

        private Long id;
        private Long peripheralNodeId;
        private String nodeName;
        private Double latitude;
        private Double longitude;
        private OffsetDateTime recordedAt;

        public TrackingEvidence() {
        }

        public Long getId() {
            return id;
        }

        public void setId(Long id) {
            this.id = id;
        }

        public Long getPeripheralNodeId() {
            return peripheralNodeId;
        }

        public void setPeripheralNodeId(Long peripheralNodeId) {
            this.peripheralNodeId = peripheralNodeId;
        }

        public String getNodeName() {
            return nodeName;
        }

        public void setNodeName(String nodeName) {
            this.nodeName = nodeName;
        }

        public Double getLatitude() {
            return latitude;
        }

        public void setLatitude(Double latitude) {
            this.latitude = latitude;
        }

        public Double getLongitude() {
            return longitude;
        }

        public void setLongitude(Double longitude) {
            this.longitude = longitude;
        }

        public OffsetDateTime getRecordedAt() {
            return recordedAt;
        }

        public void setRecordedAt(OffsetDateTime recordedAt) {
            this.recordedAt = recordedAt;
        }
    }

    public static class TripEventEvidence implements Serializable {
        private static final long serialVersionUID = 1L;

        private UUID id;
        private String eventType;
        private OffsetDateTime eventAt;
        private BigDecimal eventVolume;
        private String incidentDescription;
        private String photoUrl;

        public TripEventEvidence() {
        }

        public UUID getId() {
            return id;
        }

        public void setId(UUID id) {
            this.id = id;
        }

        public String getEventType() {
            return eventType;
        }

        public void setEventType(String eventType) {
            this.eventType = eventType;
        }

        public OffsetDateTime getEventAt() {
            return eventAt;
        }

        public void setEventAt(OffsetDateTime eventAt) {
            this.eventAt = eventAt;
        }

        public BigDecimal getEventVolume() {
            return eventVolume;
        }

        public void setEventVolume(BigDecimal eventVolume) {
            this.eventVolume = eventVolume;
        }

        public String getIncidentDescription() {
            return incidentDescription;
        }

        public void setIncidentDescription(String incidentDescription) {
            this.incidentDescription = incidentDescription;
        }

        public String getPhotoUrl() {
            return photoUrl;
        }

        public void setPhotoUrl(String photoUrl) {
            this.photoUrl = photoUrl;
        }
    }
}
