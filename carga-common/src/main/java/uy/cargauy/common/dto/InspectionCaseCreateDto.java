package uy.cargauy.common.dto;

import java.io.Serializable;
import java.util.UUID;

public class InspectionCaseCreateDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long vehicleId;
    private Long tripId;
    private String caseType;
    private String evidence;
    private String dedupKey;
    private Long weighingId;
    private Long trackingPositionId;
    private UUID tripEventId;
    private String actionGrounds;

    public InspectionCaseCreateDto() {
    }

    public Long getVehicleId() {
        return vehicleId;
    }

    public void setVehicleId(Long vehicleId) {
        this.vehicleId = vehicleId;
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

    public String getActionGrounds() {
        return actionGrounds;
    }

    public void setActionGrounds(String actionGrounds) {
        this.actionGrounds = actionGrounds;
    }
}
