package uy.cargauy.ejb.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uy.cargauy.ejb.client.GeoRoutingClientBean.GeoPoint;
import uy.cargauy.ejb.client.GeoRoutingClientBean.RouteResult;

class GeoRoutingClientBeanTest {

    private int responseStatusCode = 200;
    private String responseBody = "{}";
    private IOException simulatedFailure;
    private GeoRoutingClientBean client;

    @BeforeEach
    void setUp() {
        responseStatusCode = 200;
        responseBody = "{}";
        simulatedFailure = null;
        client = new GeoRoutingClientBean(
                new StubHttpClient(),
                new ObjectMapper(),
                "https://direcciones.ide.uy/api/v1/geocode/direcUnica",
                "https://router.project-osrm.org");
    }

    @Test
    @DisplayName("CU-18c: parseIdeCoordinates extrae coordenadas de IDE direcUnica en distintos formatos JSON")
    void parseIdeCoordinatesHandlesMultipleJsonShapes() {
        responseStatusCode = 200;
        responseBody = """
                {
                  "calle": "18 DE JULIO",
                  "numeroPuerta": 1455,
                  "departamento": "MONTEVIDEO",
                  "geometria": {
                    "type": "Point",
                    "coordinates": [-56.1667, -34.8833]
                  }
                }
                """;

        GeoPoint pt1 = client.geocodeAddress("18 de Julio 1455, Montevideo");
        assertNotNull(pt1);
        assertEquals(-34.8833, pt1.latitude(), 0.0001);
        assertEquals(-56.1667, pt1.longitude(), 0.0001);

        String flatJson = """
                {
                  "direccion": "Colonia del Sacramento",
                  "lat": -34.4626,
                  "lng": -57.8398
                }
                """;
        GeoPoint pt2 = client.parseIdeCoordinates(flatJson);
        assertNotNull(pt2);
        assertEquals(-34.4626, pt2.latitude(), 0.0001);
        assertEquals(-57.8398, pt2.longitude(), 0.0001);
    }

    @Test
    @DisplayName("CU-18c: fetchRoute parsea la polilínea de OSRM y calcula la distancia en km")
    void fetchRouteParsesOsrmGeoJson() {
        responseStatusCode = 200;
        responseBody = """
                {
                  "code": "Ok",
                  "routes": [
                    {
                      "distance": 177500.0,
                      "duration": 9200.0,
                      "geometry": {
                        "type": "LineString",
                        "coordinates": [
                          [-56.1667, -34.8833],
                          [-56.6180, -34.6750],
                          [-57.8398, -34.4626]
                        ]
                      }
                    }
                  ]
                }
                """;

        RouteResult result = client.fetchRoute(-34.8833, -56.1667, -34.4626, -57.8398);
        assertNotNull(result);
        assertEquals(3, result.points().size());
        assertEquals(-34.8833, result.points().get(0).latitude(), 0.0001);
        assertEquals(-56.1667, result.points().get(0).longitude(), 0.0001);
        assertEquals("177.500", result.distanceKm().toPlainString());

        List<GeoPoint> roundTrip = client.parseStoredPolyline(result.polylineJson());
        assertEquals(3, roundTrip.size());
    }

    @Test
    @DisplayName("CU-18c (Modo degradado): Fallas HTTP o excepciones de red en IDE u OSRM devuelven null sin lanzar excepción")
    void degradedModeReturnsNullOnFailures() {
        responseStatusCode = 503;
        responseBody = "{\"error\":\"Service Unavailable\"}";

        assertNull(client.geocodeAddress("Montevideo"));
        assertNull(client.fetchRoute(-34.88, -56.16, -34.46, -57.83));

        simulatedFailure = new HttpTimeoutException("Simulated network timeout");

        assertNull(client.geocodeAddress("Montevideo"));
        assertNull(client.fetchRoute(-34.88, -56.16, -34.46, -57.83));
    }

    @Test
    @DisplayName("CU-18c: minDistanceToPolylineKm calcula correctamente la distancia mínima de un punto a los segmentos de la ruta")
    void minDistanceToPolylineKmCalculatesAccurateDistance() {
        List<GeoPoint> polyline = List.of(
                new GeoPoint(-34.8833, -56.1667),
                new GeoPoint(-34.6750, -56.6180),
                new GeoPoint(-34.4626, -57.8398)
        );

        double onVertex = GeoRoutingClientBean.minDistanceToPolylineKm(-34.6750, -56.6180, polyline);
        assertEquals(0.0, onVertex, 0.01);

        double shiftedNorth = GeoRoutingClientBean.minDistanceToPolylineKm(-34.5750, -56.6180, polyline);
        assertTrue(shiftedNorth > 9.0 && shiftedNorth < 12.0, "Distancia obtenida: " + shiftedNorth);
    }

    private final class StubHttpClient extends HttpClient {
        @Override
        public <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> responseBodyHandler)
                throws IOException {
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
}
