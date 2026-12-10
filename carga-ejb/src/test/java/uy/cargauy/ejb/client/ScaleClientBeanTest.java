package uy.cargauy.ejb.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.Authenticator;
import java.net.CookieHandler;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uy.cargauy.ejb.dto.ScaleWeighingDto;

class ScaleClientBeanTest {

    private ScaleClientBean scaleClient;
    private int responseStatusCode = 200;
    private String responseBody = "{}";
    private IOException simulatedFailure;
    private HttpRequest lastRequest;

    @BeforeEach
    void setUp() {
        responseStatusCode = 200;
        responseBody = "{}";
        simulatedFailure = null;
        lastRequest = null;

        HttpClient stubHttpClient = new StubHttpClient();
        scaleClient = new ScaleClientBean(stubHttpClient, new ObjectMapper());
        System.setProperty("BALANZAS_URL", "http://localhost:8081");
        System.setProperty("SCALE_CLIENT_KEY", "test-scale-key");
    }

    @AfterEach
    void tearDown() {
        System.clearProperty("BALANZAS_URL");
        System.clearProperty("SCALE_CLIENT_KEY");
    }

    @Test
    void testFetchWeighingsSuccess() {
        responseStatusCode = 200;
        responseBody = "{" +
                "\"licensePlate\": \"ATP 1234\"," +
                "\"date\": \"2026-11-07\"," +
                "\"unit\": \"kg\"," +
                "\"weighings\": [" +
                "  {" +
                "    \"peripheralNodeId\": 1," +
                "    \"nodeType\": \"SCALE\"," +
                "    \"tollName\": \"Peaje Pando\"," +
                "    \"recordedAt\": \"2026-11-07T10:15:30Z\"," +
                "    \"recordedWeight\": 24500.0" +
                "  }" +
                "]" +
                "}";

        List<ScaleWeighingDto> results = scaleClient.fetchWeighings("ATP 1234", LocalDate.of(2026, 11, 7));

        assertNotNull(results);
        assertEquals(1, results.size());
        assertEquals(1L, (long) results.get(0).getPeripheralNodeId());
        assertEquals("Peaje Pando", results.get(0).getTollName());
        assertEquals(24500.0, results.get(0).getRecordedWeight(), 0.001);
        assertNotNull(lastRequest);
        assertEquals(
                "http://localhost:8081/balanzas/pesajes?licensePlate=ATP+1234&date=2026-11-07",
                lastRequest.uri().toString());
        assertEquals("Central test-scale-key",
                lastRequest.headers().firstValue("Authorization").orElseThrow());
    }

    @Test
    void testFetchWeighingsServiceUnavailable503() {
        responseStatusCode = 503;
        responseBody = "{\"error\": \"Service Unavailable\"}";

        List<ScaleWeighingDto> results = scaleClient.fetchWeighings("ATP 1234", LocalDate.of(2026, 11, 7));

        assertNotNull(results);
        assertTrue(results.isEmpty(), "Debe retornar lista vacía en modo degradado ante 503");
    }

    @Test
    void testFetchWeighingsUnauthorized401() {
        responseStatusCode = 401;
        responseBody = "{\"error\": \"UNAUTHORIZED\"}";

        List<ScaleWeighingDto> results = scaleClient.fetchWeighings("ATP 1234", LocalDate.of(2026, 11, 7));

        assertTrue(results.isEmpty(), "Debe continuar en modo degradado ante una clave rechazada");
        assertEquals("Central test-scale-key",
                lastRequest.headers().firstValue("Authorization").orElseThrow());
    }

    @Test
    void testFetchWeighingsTimeout() {
        simulatedFailure = new HttpTimeoutException("request timed out");

        List<ScaleWeighingDto> results = scaleClient.fetchWeighings("ATP 1234", LocalDate.of(2026, 11, 7));

        assertNotNull(results);
        assertTrue(results.isEmpty(), "Debe activar el modo degradado y retornar lista vacía ante un timeout de red");
    }

    private final class StubHttpClient extends HttpClient {
        @Override
        public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> responseBodyHandler)
                throws IOException {
            lastRequest = request;
            if (simulatedFailure != null) {
                throw simulatedFailure;
            }
            @SuppressWarnings("unchecked")
            T body = (T) responseBody;
            return new StubHttpResponse<>(request, responseStatusCode, body);
        }

        @Override
        public <T> CompletableFuture<HttpResponse<T>> sendAsync(
                HttpRequest request, HttpResponse.BodyHandler<T> responseBodyHandler) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <T> CompletableFuture<HttpResponse<T>> sendAsync(
                HttpRequest request,
                HttpResponse.BodyHandler<T> responseBodyHandler,
                HttpResponse.PushPromiseHandler<T> pushPromiseHandler) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<CookieHandler> cookieHandler() {
            return Optional.empty();
        }

        @Override
        public Optional<Duration> connectTimeout() {
            return Optional.of(Duration.ofSeconds(3));
        }

        @Override
        public Redirect followRedirects() {
            return Redirect.NEVER;
        }

        @Override
        public Optional<ProxySelector> proxy() {
            return Optional.empty();
        }

        @Override
        public SSLContext sslContext() {
            return null;
        }

        @Override
        public SSLParameters sslParameters() {
            return new SSLParameters();
        }

        @Override
        public Optional<Authenticator> authenticator() {
            return Optional.empty();
        }

        @Override
        public Version version() {
            return Version.HTTP_1_1;
        }

        @Override
        public Optional<Executor> executor() {
            return Optional.empty();
        }
    }

    private record StubHttpResponse<T>(HttpRequest request, int statusCode, T body) implements HttpResponse<T> {
        @Override
        public Optional<HttpResponse<T>> previousResponse() {
            return Optional.empty();
        }

        @Override
        public HttpHeaders headers() {
            return HttpHeaders.of(Map.of("Content-Type", List.of("application/json")), (a, b) -> true);
        }

        @Override
        public Optional<SSLSession> sslSession() {
            return Optional.empty();
        }

        @Override
        public URI uri() {
            return request.uri();
        }

        @Override
        public HttpClient.Version version() {
            return HttpClient.Version.HTTP_1_1;
        }
    }
    @Test
    void testFetchWeighingsFromUrlSuccess() {
        responseStatusCode = 200;
        responseBody = "{" +
                "\"nodeId\": 2," +
                "\"nodeType\": \"SCALE\"," +
                "\"tollName\": \"Peaje Solís\"," +
                "\"weighings\": [" +
                "  {" +
                "    \"peripheralNodeId\": 2," +
                "    \"nodeType\": \"SCALE\"," +
                "    \"tollName\": \"Peaje Solís\"," +
                "    \"recordedAt\": \"2026-11-14T12:00:00Z\"," +
                "    \"recordedWeight\": 18000.0" +
                "  }" +
                "]" +
                "}";

        String customBaseUrl = "http://localhost:8082";
        List<ScaleWeighingDto> results = scaleClient.fetchWeighingsFromUrl(customBaseUrl, LocalDate.of(2026, 11, 14));

        assertNotNull(results);
        assertEquals(1, results.size());
        assertEquals(2L, (long) results.get(0).getPeripheralNodeId());
        assertEquals("Peaje Solís", results.get(0).getTollName());
        assertEquals(18000.0, results.get(0).getRecordedWeight(), 0.001);
        assertNotNull(lastRequest);
        assertEquals(
                "http://localhost:8082/balanzas/pesajes?date=2026-11-14",
                lastRequest.uri().toString());
        assertEquals("Central test-scale-key",
                lastRequest.headers().firstValue("Authorization").orElseThrow());
    }
}
