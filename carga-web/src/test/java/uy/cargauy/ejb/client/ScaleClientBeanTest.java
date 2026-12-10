package uy.cargauy.ejb.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class ScaleClientBeanTest {

    @AfterEach
    void clearScaleUrl() {
        System.clearProperty("BALANZAS_URL");
    }

    @Test
    void sendsCentralCredentialAndTreatsUnauthorizedScaleAsDegraded() throws Exception {
        System.setProperty("BALANZAS_URL", "http://balanza.test");
        HttpClient client = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(401);
        when(client.send(any(HttpRequest.class),
                org.mockito.ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenReturn(response);

        ScaleClientBean bean = new ScaleClientBean(client, new ObjectMapper(), "central-secret");

        List<?> weighings = bean.fetchWeighings("ATP 1234", LocalDate.of(2026, 11, 16));

        ArgumentCaptor<HttpRequest> request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(client).send(request.capture(), any());
        assertEquals("Central central-secret",
                request.getValue().headers().firstValue("Authorization").orElseThrow());
        assertTrue(weighings.isEmpty());
    }
}
