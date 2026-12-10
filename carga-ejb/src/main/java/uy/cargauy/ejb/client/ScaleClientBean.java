package uy.cargauy.ejb.client;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import jakarta.annotation.PostConstruct;
import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.inject.Inject;

import uy.cargauy.ejb.ObservabilityMetricsBean;
import uy.cargauy.ejb.dto.ScaleResponseDto;
import uy.cargauy.ejb.dto.ScaleWeighingDto;
import uy.cargauy.entity.PeripheralNode;
import uy.cargauy.entity.PeripheralNodeType;

@Stateless
public class ScaleClientBean {

    private static final Logger LOGGER = Logger.getLogger(ScaleClientBean.class.getName());
    private static final String DEFAULT_SCALE_URL = "http://localhost:8081";

    @PersistenceContext
    private EntityManager em;

    private HttpClient httpClient;
    private ObjectMapper objectMapper;
    private String scaleClientKey;

    @Inject
    private ObservabilityMetricsBean metricsBean;

    public ScaleClientBean() {
    }

    ScaleClientBean(HttpClient httpClient, ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
    }

    ScaleClientBean(HttpClient httpClient, ObjectMapper objectMapper, String scaleClientKey) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.scaleClientKey = scaleClientKey;
    }

    @PostConstruct
    public void init() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        this.objectMapper = new ObjectMapper();
        this.scaleClientKey = configuredScaleClientKey();
    }

    private void recordScaleError() {
        if (metricsBean != null) {
            metricsBean.incrementErroresBalanzas();
        }
    }

    /**
     * Obtiene todas las balanzas activas configuradas en BD con su base_url.
     */
    public List<PeripheralNode> findActiveScalesWithBaseUrl() {
        return em.createQuery(
                "SELECT p FROM PeripheralNode p " +
                "WHERE p.nodeType = :nodeType " +
                "AND p.active = true " +
                "AND p.baseUrl IS NOT NULL " +
                "AND TRIM(p.baseUrl) <> ''",
                PeripheralNode.class
        )
        .setParameter("nodeType", PeripheralNodeType.SCALE)
        .getResultList();
    }

    /**
     * Recolecta los pesajes de todas las balanzas activas registradas en peripheral_node.
     */
    public List<ScaleWeighingDto> fetchAllActiveScaleWeighings(LocalDate date) {
        List<PeripheralNode> activeScales = findActiveScalesWithBaseUrl();
        List<ScaleWeighingDto> allWeighings = new ArrayList<>();

        for (PeripheralNode scale : activeScales) {
            List<ScaleWeighingDto> scaleWeighings = fetchWeighingsFromUrl(scale.getBaseUrl(), date);
            allWeighings.addAll(scaleWeighings);
        }

        return allWeighings;
    }

    /**
     * Consulta los pesajes de una balanza específica utilizando su base_url dinámica (Tarea N8).
     */
    public List<ScaleWeighingDto> fetchWeighingsFromUrl(String customBaseUrl, LocalDate date) {
        String baseUrl = (customBaseUrl != null && !customBaseUrl.isBlank()) ? customBaseUrl.trim() : DEFAULT_SCALE_URL;
        String targetDate = (date != null) ? date.toString() : LocalDate.now().toString();
        if (scaleClientKey().isBlank()) {
            LOGGER.warning("Modo degradado: SCALE_CLIENT_KEY no está configurada.");
            return Collections.emptyList();
        }

        try {
            String uriStr = String.format("%s/balanzas/pesajes?date=%s", baseUrl, targetDate);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(uriStr))
                    .timeout(Duration.ofSeconds(4))
                    .header("Authorization", "Central " + scaleClientKey())
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                ScaleResponseDto dto = objectMapper.readValue(response.body(), ScaleResponseDto.class);
                return dto != null && dto.getWeighings() != null ? dto.getWeighings() : Collections.emptyList();
            } else if (response.statusCode() == 503) {
                recordScaleError();
                LOGGER.warning("Modo degradado: La balanza en " + baseUrl + " respondió 503 Service Unavailable.");
                return Collections.emptyList();
            } else if (response.statusCode() == 401) {
                recordScaleError();
                LOGGER.warning("Modo degradado: La balanza en " + baseUrl + " rechazó la credencial del central (401).");
                return Collections.emptyList();
            } else {
                recordScaleError();
                LOGGER.log(Level.WARNING, "Respuesta no esperada de balanza url={0} status={1}", new Object[]{baseUrl, response.statusCode()});
                return Collections.emptyList();
            }
        } catch (Exception e) {
            recordScaleError();
            LOGGER.log(Level.SEVERE, "Modo degradado activado: Falla al conectar con balanza en " + baseUrl + " (" + e.getMessage() + ")", e);
            return Collections.emptyList();
        }
    }

    public List<ScaleWeighingDto> fetchWeighings(String licensePlate, LocalDate date) {
        String baseUrl = System.getenv().getOrDefault("BALANZAS_URL", DEFAULT_SCALE_URL);
        if (System.getProperty("BALANZAS_URL") != null) {
            baseUrl = System.getProperty("BALANZAS_URL");
        }

        String targetDate = (date != null) ? date.toString() : LocalDate.now().toString();
        if (scaleClientKey().isBlank()) {
            LOGGER.warning("Modo degradado: SCALE_CLIENT_KEY no está configurada para la matrícula: " + licensePlate);
            return Collections.emptyList();
        }

        try {
            String encodedLicense = URLEncoder.encode(licensePlate, StandardCharsets.UTF_8);
            String uriStr = String.format("%s/balanzas/pesajes?licensePlate=%s&date=%s", baseUrl, encodedLicense, targetDate);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(uriStr))
                    .timeout(Duration.ofSeconds(4))
                    .header("Authorization", "Central " + scaleClientKey())
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() == 200) {
                ScaleResponseDto dto = objectMapper.readValue(response.body(), ScaleResponseDto.class);
                return dto != null && dto.getWeighings() != null ? dto.getWeighings() : Collections.emptyList();
            } else if (response.statusCode() == 503) {
                recordScaleError();
                LOGGER.warning("Modo degradado: La balanza respondió 503 Service Unavailable para matricula: " + licensePlate);
                return Collections.emptyList();
            } else if (response.statusCode() == 401) {
                recordScaleError();
                LOGGER.warning("Modo degradado: La balanza rechazó la credencial del central (401) para matricula: " + licensePlate);
                return Collections.emptyList();
            } else {
                recordScaleError();
                LOGGER.log(Level.WARNING, "Respuesta no esperada de balanza status={0}", response.statusCode());
                return Collections.emptyList();
            }
        } catch (Exception e) {
            recordScaleError();
            LOGGER.log(Level.SEVERE, "Modo degradado activado: Falla al consultar balanza (" + e.getMessage() + ")", e);
            return Collections.emptyList();
        }
    }

    private String scaleClientKey() {
        return scaleClientKey != null ? scaleClientKey : configuredScaleClientKey();
    }

    private static String configuredScaleClientKey() {
        String systemProperty = System.getProperty("SCALE_CLIENT_KEY");
        if (systemProperty != null) {
            return systemProperty.trim();
        }
        return System.getenv().getOrDefault("SCALE_CLIENT_KEY", "").trim();
    }
}
