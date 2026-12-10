package uy.cargauy.ejb.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.ejb.Stateless;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Cliente para geocodificación de direcciones con IDE Uruguay (direcUnica)
 * y cálculo de rutas reales por calles/rutas con OSRM (CU-18c).
 *
 * Opera siempre con modo degradado: si IDE u OSRM fallan, dan timeout o
 * devuelven respuestas vacías/inválidas, registra un WARNING en el log
 * y devuelve null sin bloquear el flujo del sistema.
 */
@Stateless
public class GeoRoutingClientBean {

    private static final Logger LOGGER = Logger.getLogger(GeoRoutingClientBean.class.getName());

    public static final String DEFAULT_IDE_GEOCODE_URL = "https://direcciones.ide.uy/api/v1/geocode/direcUnica";
    public static final String DEFAULT_ROUTING_URL = "https://router.project-osrm.org";

    private static final double MIN_UY_LAT = -36.0;
    private static final double MAX_UY_LAT = -29.5;
    private static final double MIN_UY_LON = -59.5;
    private static final double MAX_UY_LON = -52.5;
    private static final double EARTH_RADIUS_KM = 6371.0088;

    public record GeoPoint(double latitude, double longitude) {
    }

    public record RouteResult(List<GeoPoint> points, String polylineJson, BigDecimal distanceKm) {
    }

    private HttpClient httpClient;
    private ObjectMapper objectMapper;
    private String ideGeocodeUrl;
    private String routingUrl;

    public GeoRoutingClientBean() {
    }

    public GeoRoutingClientBean(HttpClient httpClient, ObjectMapper objectMapper) {
        this(httpClient, objectMapper, null, null);
    }

    public GeoRoutingClientBean(
            HttpClient httpClient,
            ObjectMapper objectMapper,
            String ideGeocodeUrl,
            String routingUrl) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper != null ? objectMapper : new ObjectMapper();
        this.ideGeocodeUrl = ideGeocodeUrl;
        this.routingUrl = routingUrl;
    }

    @PostConstruct
    public void init() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        this.objectMapper = new ObjectMapper();
    }

    /**
     * Geocodifica una dirección en Uruguay utilizando el servicio direcUnica de IDE.
     * Si IDE falla o no devuelve coordenadas válidas, registra un aviso y devuelve null.
     */
    public GeoPoint geocodeAddress(String address) {
        if (address == null || address.isBlank()) {
            return null;
        }
        HttpClient client = ensureHttpClient();
        String baseUrl = resolveIdeGeocodeUrl();
        try {
            String encoded = URLEncoder.encode(address.trim(), StandardCharsets.UTF_8);
            String separator = baseUrl.contains("?") ? "&" : "?";
            String uriStr = baseUrl + separator + "q=" + encoded + "&direccion=" + encoded;

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(uriStr))
                    .timeout(Duration.ofSeconds(4))
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                LOGGER.log(Level.WARNING,
                        "Modo degradado IDE (direcUnica): respuesta HTTP {0} al geocodificar \"{1}\".",
                        new Object[]{response.statusCode(), address});
                return null;
            }

            GeoPoint point = parseIdeCoordinates(response.body());
            if (point == null) {
                point = geocodeCandidatesFallback(client, baseUrl, encoded);
            }
            if (point == null) {
                LOGGER.log(Level.WARNING,
                        "Modo degradado IDE (direcUnica): no se obtuvieron coordenadas válidas para \"{0}\".",
                        address);
            }
            return point;
        } catch (Exception e) {
            LOGGER.log(Level.WARNING,
                    "Modo degradado IDE (direcUnica): falla al geocodificar \"" + address + "\" (" + e.getMessage() + ")");
            return null;
        }
    }

    private GeoPoint geocodeCandidatesFallback(HttpClient client, String baseUrl, String encodedAddress) {
        try {
            String candidatesBase = baseUrl.contains("/direcUnica")
                    ? baseUrl.replace("/direcUnica", "/candidates")
                    : baseUrl;
            String separator = candidatesBase.contains("?") ? "&" : "?";
            String uriStr = candidatesBase + separator + "soloLocalidad=true&q=" + encodedAddress + "&direccion=" + encodedAddress;

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(uriStr))
                    .timeout(Duration.ofSeconds(4))
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                return parseIdeCoordinates(response.body());
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /**
     * Consulta una vez a OSRM la ruta vial entre dos puntos y devuelve la polilínea.
     * Si OSRM falla o no encuentra ruta, registra un aviso en el log y devuelve null.
     */
    public RouteResult fetchRoute(double originLat, double originLon, double destinationLat, double destinationLon) {
        HttpClient client = ensureHttpClient();
        String base = resolveRoutingUrl();
        if (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }

        try {
            String coordsPath = String.format(
                    Locale.ROOT,
                    "%.6f,%.6f;%.6f,%.6f",
                    originLon, originLat, destinationLon, destinationLat);
            String uriStr = base.contains("/route/v1/")
                    ? base + "/" + coordsPath + "?overview=simplified&geometries=geojson"
                    : base + "/route/v1/driving/" + coordsPath + "?overview=simplified&geometries=geojson";

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(uriStr))
                    .timeout(Duration.ofSeconds(4))
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                LOGGER.log(Level.WARNING,
                        "Modo degradado OSRM: respuesta HTTP {0} al calcular ruta ({1},{2}) -> ({3},{4}).",
                        new Object[]{response.statusCode(), originLat, originLon, destinationLat, destinationLon});
                return null;
            }

            RouteResult route = parseOsrmRoute(response.body());
            if (route == null || route.points().size() < 2) {
                LOGGER.log(Level.WARNING,
                        "Modo degradado OSRM: respuesta sin polilínea válida para ({0},{1}) -> ({2},{3}).",
                        new Object[]{originLat, originLon, destinationLat, destinationLon});
                return null;
            }
            return route;
        } catch (Exception e) {
            LOGGER.log(Level.WARNING,
                    "Modo degradado OSRM: falla al consultar ruta (" + e.getMessage() + ")");
            return null;
        }
    }

    /**
     * Parsea la respuesta JSON de direcUnica de IDE Uruguay extrayendo (lat, lon) en EPSG:4326.
     */
    public GeoPoint parseIdeCoordinates(String jsonBody) {
        if (jsonBody == null || jsonBody.isBlank()) {
            return null;
        }
        try {
            JsonNode root = ensureObjectMapper().readTree(jsonBody);
            return extractGeoPointFromNode(root);
        } catch (Exception e) {
            return null;
        }
    }

    private GeoPoint extractGeoPointFromNode(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        if (node.isArray()) {
            // Si es un par [lon, lat] o [lat, lon] numérico
            if (node.size() >= 2 && node.get(0).isNumber() && node.get(1).isNumber()) {
                GeoPoint pair = normalizeCoordPair(node.get(0).asDouble(), node.get(1).asDouble());
                if (pair != null) {
                    return pair;
                }
            }
            for (JsonNode child : node) {
                GeoPoint found = extractGeoPointFromNode(child);
                if (found != null) {
                    return found;
                }
            }
            return null;
        }
        if (!node.isObject()) {
            return null;
        }

        // 1. GeoJSON coordinates: [lon, lat]
        JsonNode coords = node.get("coordinates");
        if (coords != null && coords.isArray() && coords.size() >= 2
                && coords.get(0).isNumber() && coords.get(1).isNumber()) {
            GeoPoint pt = normalizeCoordPair(coords.get(0).asDouble(), coords.get(1).asDouble());
            if (pt != null) {
                return pt;
            }
        }

        // 2. Propiedades directas (lat/lon, latitud/longitud, puntoY/puntoX, y/x)
        Double lat = firstNumeric(node, "lat", "latitude", "latitud", "puntoY", "y");
        Double lon = firstNumeric(node, "lng", "lon", "longitude", "longitud", "puntoX", "x");
        if (lat != null && lon != null) {
            GeoPoint pt = normalizeCoordPair(lat, lon);
            if (pt != null) {
                return pt;
            }
        }

        // 3. Objetos anidados habituales en IDE direcUnica (geometria, geometry, ubicacion, direccion, data, results, candidates)
        String[] nestedKeys = {"geometria", "geometry", "ubicacion", "location", "punto", "point", "direccion", "data", "result", "results", "candidates", "features"};
        for (String key : nestedKeys) {
            if (node.has(key)) {
                GeoPoint found = extractGeoPointFromNode(node.get(key));
                if (found != null) {
                    return found;
                }
            }
        }

        return null;
    }

    private static Double firstNumeric(JsonNode node, String... fieldNames) {
        for (String name : fieldNames) {
            JsonNode val = node.get(name);
            if (val != null && !val.isNull()) {
                if (val.isNumber()) {
                    return val.asDouble();
                }
                if (val.isTextual()) {
                    try {
                        return Double.parseDouble(val.asText().trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        return null;
    }

    private static GeoPoint normalizeCoordPair(double a, double b) {
        if (!Double.isFinite(a) || !Double.isFinite(b) || (a == 0.0 && b == 0.0)) {
            return null;
        }
        // Caso 1: a es latitud en Uruguay [-36..-29.5] y b es longitud en Uruguay [-59.5..-52.5]
        if (a >= MIN_UY_LAT && a <= MAX_UY_LAT && b >= MIN_UY_LON && b <= MAX_UY_LON) {
            return new GeoPoint(a, b);
        }
        // Caso 2: GeoJSON [lon, lat] donde a es longitud [-59.5..-52.5] y b es latitud [-36..-29.5]
        if (b >= MIN_UY_LAT && b <= MAX_UY_LAT && a >= MIN_UY_LON && a <= MAX_UY_LON) {
            return new GeoPoint(b, a);
        }
        // Caso general WGS84
        if (a >= -90.0 && a <= 90.0 && b >= -180.0 && b <= 180.0) {
            return new GeoPoint(a, b);
        }
        if (b >= -90.0 && b <= 90.0 && a >= -180.0 && a <= 180.0) {
            return new GeoPoint(b, a);
        }
        return null;
    }

    /**
     * Parsea la respuesta JSON de OSRM (/route/v1/driving/...?geometries=geojson)
     * y serializa la polilínea como [[lat, lon], ...].
     */
    public RouteResult parseOsrmRoute(String jsonBody) {
        if (jsonBody == null || jsonBody.isBlank()) {
            return null;
        }
        try {
            ObjectMapper mapper = ensureObjectMapper();
            JsonNode root = mapper.readTree(jsonBody);
            JsonNode routes = root.get("routes");
            if (routes == null || !routes.isArray() || routes.isEmpty()) {
                return null;
            }
            JsonNode firstRoute = routes.get(0);
            BigDecimal distanceKm = null;
            if (firstRoute.has("distance") && firstRoute.get("distance").isNumber()) {
                double meters = firstRoute.get("distance").asDouble();
                distanceKm = BigDecimal.valueOf(meters / 1000.0).setScale(3, RoundingMode.HALF_UP);
            }

            List<GeoPoint> points = new ArrayList<>();
            JsonNode geometry = firstRoute.get("geometry");
            if (geometry != null && geometry.isObject() && geometry.has("coordinates")) {
                JsonNode coords = geometry.get("coordinates");
                if (coords.isArray()) {
                    for (JsonNode pt : coords) {
                        if (pt.isArray() && pt.size() >= 2 && pt.get(0).isNumber() && pt.get(1).isNumber()) {
                            double lon = pt.get(0).asDouble();
                            double lat = pt.get(1).asDouble();
                            points.add(new GeoPoint(lat, lon));
                        }
                    }
                }
            } else if (geometry != null && geometry.isTextual()) {
                points.addAll(decodeEncodedPolyline(geometry.asText()));
            }

            if (points.size() < 2) {
                return null;
            }
            String polylineJson = serializePolyline(points);
            return new RouteResult(points, polylineJson, distanceKm);
        } catch (Exception e) {
            return null;
        }
    }

    public static String serializePolyline(List<GeoPoint> points) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < points.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            GeoPoint p = points.get(i);
            sb.append(String.format(Locale.ROOT, "[%.6f,%.6f]", p.latitude(), p.longitude()));
        }
        sb.append(']');
        return sb.toString();
    }

    public List<GeoPoint> parseStoredPolyline(String polylineText) {
        if (polylineText == null || polylineText.isBlank()) {
            return List.of();
        }
        String trimmed = polylineText.trim();
        try {
            if (trimmed.startsWith("[")) {
                JsonNode node = ensureObjectMapper().readTree(trimmed);
                List<GeoPoint> points = new ArrayList<>();
                if (node.isArray()) {
                    for (JsonNode item : node) {
                        if (item.isArray() && item.size() >= 2 && item.get(0).isNumber() && item.get(1).isNumber()) {
                            GeoPoint pt = normalizeCoordPair(item.get(0).asDouble(), item.get(1).asDouble());
                            if (pt != null) {
                                points.add(pt);
                            }
                        } else if (item.isObject()) {
                            GeoPoint pt = extractGeoPointFromNode(item);
                            if (pt != null) {
                                points.add(pt);
                            }
                        }
                    }
                }
                return points;
            }
            return decodeEncodedPolyline(trimmed);
        } catch (Exception e) {
            return List.of();
        }
    }

    /**
     * Decodifica una polilínea en formato Encoded Polyline Algorithm (precisión 1e-5).
     */
    public static List<GeoPoint> decodeEncodedPolyline(String encoded) {
        List<GeoPoint> poly = new ArrayList<>();
        if (encoded == null || encoded.isBlank()) {
            return poly;
        }
        int index = 0;
        int len = encoded.length();
        int lat = 0;
        int lng = 0;
        while (index < len) {
            int b;
            int shift = 0;
            int result = 0;
            do {
                if (index >= len) {
                    return poly;
                }
                b = encoded.charAt(index++) - 63;
                result |= (b & 0x1f) << shift;
                shift += 5;
            } while (b >= 0x20);
            int dlat = ((result & 1) != 0 ? ~(result >> 1) : (result >> 1));
            lat += dlat;

            shift = 0;
            result = 0;
            do {
                if (index >= len) {
                    return poly;
                }
                b = encoded.charAt(index++) - 63;
                result |= (b & 0x1f) << shift;
                shift += 5;
            } while (b >= 0x20);
            int dlng = ((result & 1) != 0 ? ~(result >> 1) : (result >> 1));
            lng += dlng;

            poly.add(new GeoPoint(lat / 1E5, lng / 1E5));
        }
        return poly;
    }

    /**
     * Calcula la distancia mínima en kilómetros desde un punto (lat, lon) a una polilínea.
     */
    public static double minDistanceToPolylineKm(double lat, double lon, List<GeoPoint> polyline) {
        if (polyline == null || polyline.isEmpty()) {
            return Double.NaN;
        }
        if (polyline.size() == 1) {
            GeoPoint only = polyline.get(0);
            return haversineKm(lat, lon, only.latitude(), only.longitude());
        }
        double minKm = Double.POSITIVE_INFINITY;
        for (int i = 0; i < polyline.size() - 1; i++) {
            GeoPoint a = polyline.get(i);
            GeoPoint b = polyline.get(i + 1);
            double dist = pointToSegmentDistanceKm(lat, lon, a.latitude(), a.longitude(), b.latitude(), b.longitude());
            if (dist < minKm) {
                minKm = dist;
            }
        }
        return minKm;
    }

    /**
     * Distancia mínima en km desde el punto P(lat, lon) al segmento [A(lat1, lon1), B(lat2, lon2)]
     * utilizando proyección equirectangular local centrada en P y distancia Haversine al punto proyectado.
     */
    public static double pointToSegmentDistanceKm(
            double lat, double lon,
            double lat1, double lon1,
            double lat2, double lon2) {
        double cosLat = Math.cos(Math.toRadians(lat));
        double ax = (lon1 - lon) * cosLat;
        double ay = (lat1 - lat);
        double bx = (lon2 - lon) * cosLat;
        double by = (lat2 - lat);

        double dx = bx - ax;
        double dy = by - ay;
        double lenSq = dx * dx + dy * dy;

        double t = 0.0;
        if (lenSq > 1e-16) {
            // Proyección del origen (0,0) sobre A + t*(B - A)
            t = -(ax * dx + ay * dy) / lenSq;
            if (t < 0.0) {
                t = 0.0;
            } else if (t > 1.0) {
                t = 1.0;
            }
        }

        double closestLat = lat1 + t * (lat2 - lat1);
        double closestLon = lon1 + t * (lon2 - lon1);
        return haversineKm(lat, lon, closestLat, closestLon);
    }

    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double rLat1 = Math.toRadians(lat1);
        double rLat2 = Math.toRadians(lat2);

        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(rLat1) * Math.cos(rLat2) * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0.0, 1.0 - a)));
        return EARTH_RADIUS_KM * c;
    }

    private HttpClient ensureHttpClient() {
        if (this.httpClient == null) {
            this.httpClient = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(3))
                    .build();
        }
        return this.httpClient;
    }

    private ObjectMapper ensureObjectMapper() {
        if (this.objectMapper == null) {
            this.objectMapper = new ObjectMapper();
        }
        return this.objectMapper;
    }

    private String resolveIdeGeocodeUrl() {
        if (this.ideGeocodeUrl != null && !this.ideGeocodeUrl.isBlank()) {
            return this.ideGeocodeUrl.trim();
        }
        String prop = System.getProperty("IDE_GEOCODE_URL");
        if (prop != null && !prop.isBlank()) {
            return prop.trim();
        }
        String env = System.getenv("IDE_GEOCODE_URL");
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        return DEFAULT_IDE_GEOCODE_URL;
    }

    private String resolveRoutingUrl() {
        if (this.routingUrl != null && !this.routingUrl.isBlank()) {
            return this.routingUrl.trim();
        }
        String prop = System.getProperty("ROUTING_URL");
        if (prop != null && !prop.isBlank()) {
            return prop.trim();
        }
        String env = System.getenv("ROUTING_URL");
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        return DEFAULT_ROUTING_URL;
    }
}
