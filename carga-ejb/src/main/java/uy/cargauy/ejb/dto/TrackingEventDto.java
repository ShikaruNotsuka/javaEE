package uy.cargauy.ejb.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.io.Serializable;

@JsonIgnoreProperties(ignoreUnknown = true)
public class TrackingEventDto implements Serializable {

    private static final long serialVersionUID = 1L;

    @JsonProperty("type")
    private String type;

    @JsonProperty("eventAt")
    private String eventAt;

    @JsonProperty("payloadValue")
    private String payloadValue;

    @JsonProperty("description")
    private String description;

    public TrackingEventDto() {
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getEventAt() {
        return eventAt;
    }

    public void setEventAt(String eventAt) {
        this.eventAt = eventAt;
    }

    public String getPayloadValue() {
        return payloadValue;
    }

    public void setPayloadValue(String payloadValue) {
        this.payloadValue = payloadValue;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }
}
