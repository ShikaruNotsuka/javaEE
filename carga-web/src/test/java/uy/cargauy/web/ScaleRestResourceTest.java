package uy.cargauy.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.ws.rs.core.Response;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uy.cargauy.ejb.client.ScaleClientBean;
import uy.cargauy.ejb.dto.ScaleWeighingDto;

class ScaleRestResourceTest {

    private boolean clientInvoked;
    private String capturedPlate;
    private LocalDate capturedDate;
    private List<ScaleWeighingDto> stubbedResponse;
    private RuntimeException stubbedError;
    private ScaleRestResource scaleRestResource;

    @BeforeEach
    void setUp() {
        clientInvoked = false;
        capturedPlate = null;
        capturedDate = null;
        stubbedResponse = List.of();
        stubbedError = null;

        ScaleClientBean stubClient = new ScaleClientBean() {
            @Override
            public List<ScaleWeighingDto> fetchWeighings(String licensePlate, LocalDate date) {
                clientInvoked = true;
                capturedPlate = licensePlate;
                capturedDate = date;
                if (stubbedError != null) {
                    throw stubbedError;
                }
                return stubbedResponse;
            }
        };
        scaleRestResource = new ScaleRestResource(stubClient);
    }

    @Test
    void testGetWeighingsSuccess() {
        String licensePlate = "ATP 1234";
        LocalDate date = LocalDate.of(2026, 11, 7);

        ScaleWeighingDto weighing = new ScaleWeighingDto();
        weighing.setPeripheralNodeId(1L);
        weighing.setTollName("Peaje Pando");
        weighing.setRecordedWeight(24500.0);

        stubbedResponse = List.of(weighing);

        Response response = scaleRestResource.getWeighings(licensePlate, "2026-11-07");

        assertNotNull(response);
        assertEquals(200, response.getStatus());
        assertTrue(clientInvoked);
        assertEquals(licensePlate, capturedPlate);
        assertEquals(date, capturedDate);

        @SuppressWarnings("unchecked")
        List<ScaleWeighingDto> resultBody = (List<ScaleWeighingDto>) response.getEntity();
        assertNotNull(resultBody);
        assertEquals(1, resultBody.size());
        assertEquals("Peaje Pando", resultBody.get(0).getTollName());
    }

    @Test
    void testGetWeighingsMissingLicensePlate() {
        Response response = scaleRestResource.getWeighings(null, "2026-11-07");

        assertNotNull(response);
        assertEquals(400, response.getStatus());
        assertTrue(response.getEntity().toString().contains("licensePlate"));
        assertFalse(clientInvoked);
    }

    @Test
    void testGetWeighingsServiceError() {
        String licensePlate = "ATP 1234";
        stubbedError = new RuntimeException("Error de red");

        Response response = scaleRestResource.getWeighings(licensePlate, "2026-11-07");

        assertNotNull(response);
        assertEquals(500, response.getStatus());
        assertTrue(response.getEntity().toString().contains("Error al consultar el servicio"));
    }
}
