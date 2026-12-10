package uy.cargauy.ejb.dto;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;

class TrackingPositionDtoTest {

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @Test
    void readsMockPayloadIgnoringExtraFields() throws Exception {
        // Mismo formato que manda mocks/tracking.py
        String json = """
                {
                  "tripId": 1,
                  "vehicleId": 1,
                  "licensePlate": "ATP 1234",
                  "peripheralNodeId": 101,
                  "nodeType": "TRACKING",
                  "latitude": -34.8833,
                  "longitude": -56.1667,
                  "recordedAt": "2026-11-16T10:00:00-03:00",
                  "events": [{"type": "LOCATION_UPDATE", "eventAt": "2026-11-16T10:00:00-03:00"}]
                }
                """;

        TrackingPositionDto dto = objectMapper.readValue(json, TrackingPositionDto.class);

        assertEquals(101L, dto.getPeripheralNodeId());
        assertEquals("ATP 1234", dto.getLicensePlate());
        assertEquals(-34.8833, dto.getLatitude());
        assertEquals(-56.1667, dto.getLongitude());
        assertEquals(OffsetDateTime.parse("2026-11-16T10:00:00-03:00").toInstant(), dto.getRecordedAt().toInstant());
    }

    @Test
    void roundTripKeepsTheSameInstant() throws Exception {
        TrackingPositionDto original = new TrackingPositionDto();
        original.setPeripheralNodeId(101L);
        original.setLicensePlate("ATP1234");
        original.setLatitude(-34.9);
        original.setLongitude(-56.1);
        original.setRecordedAt(OffsetDateTime.parse("2026-11-16T10:00:00-03:00"));

        String json = objectMapper.writeValueAsString(original);
        TrackingPositionDto copy = objectMapper.readValue(json, TrackingPositionDto.class);

        assertEquals(original.getRecordedAt().toInstant(), copy.getRecordedAt().toInstant());
        assertEquals(original.getPeripheralNodeId(), copy.getPeripheralNodeId());
    }
}
