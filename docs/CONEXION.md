# Guía de Conexión: Componente Central (`carga-app`) $\leftrightarrow$ `carga-mocks`

Este documento explica paso a paso cómo integrar los EJBs y recursos REST del **Componente Central** (`carga-ejb` y `carga-web` corriendo sobre WildFly 41 / Jakarta EE 10) con los tres módulos del simulador [`carga-mocks`](../mocks/) documentados en [`docs/MOCKS.md`](MOCKS.md).

---

## 1. Configuración de Red y Variables de Entorno en WildFly

En [`docker-compose.yml`](../docker-compose.yml), el contenedor `carga-app` ya recibe inyectadas las variables de entorno que apuntan al contenedor `carga-mocks` dentro de la red interna `carga-net`:

```yaml
MOCKS_HOST: carga-mocks
MOCKS_PORT: 8081
```

Para que el código Java funcione **tanto dentro de Docker como en un WildFly local fuera de Docker**, se recomienda resolver la URL base con un helper centralizado en `carga-ejb`:

```java
package uy.cargauy.ejb;

public final class MocksConfig {

    private MocksConfig() {}

    public static String baseUrl() {
        String host = System.getenv().getOrDefault("MOCKS_HOST", "localhost");
        String port = System.getenv().getOrDefault("MOCKS_PORT", "8081");
        return "http://" + host + ":" + port;
    }
}
```

- **En Docker (`carga-app`):** `MocksConfig.baseUrl()` resuelve a `http://carga-mocks:8081`.
- **En desarrollo local (fuera de Docker):** resuelve automáticamente a `http://localhost:8081`.

---

## 2. Conexión con el Módulo de Balanzas (`SCALE` — Tarea B11 y Modo Degradado)

### 2.1. Flujo de Integración (Pull: Central $\rightarrow$ Mock)

1. Cuando el componente central necesita consultar los pesajes de un vehículo (por ejemplo, al auditar un viaje o verificar exceso de carga), un EJB invoca:
   ```http
   Authorization: Central <SCALE_CLIENT_KEY>
   GET http://carga-mocks:8081/balanzas/pesajes?licensePlate=ATP%201234&date=2026-10-31
   ```
2. **Modo Normal (`200 OK`):** El EJB recibe la lista `weighings`, registra las mediciones en la tabla `weighing` asociadas al `peripheral_node` de tipo `SCALE` y evalúa si el peso supera la capacidad máxima declarada del vehículo (`vehicle.weight + vehicle.load_capacity`).
3. **Modo Degradado (`401`, `503` o *Timeout*):** La balanza rechaza una clave ausente o incorrecta con `401`. También se degrada ante caída simulada, tasa de error o demora (`delayMs`) mayor al *timeout*. El EJB registra el rechazo/fallo y permite continuar la operación sin bloqueo.

`SCALE_CLIENT_KEY` se configura en `.env` y se inyecta tanto en `carga-app` como en `carga-mocks`. No debe publicarse ni guardarse en el repositorio.

### 2.2. Ejemplo de Cliente en `carga-ejb` (con Modo Degradado)

```java
package uy.cargauy.ejb;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.ejb.Stateless;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.logging.Level;
import java.util.logging.Logger;

@Stateless
public class ScaleClientBean {

    private static final Logger LOG = Logger.getLogger(ScaleClientBean.class.getName());
    private static final Duration TIMEOUT = Duration.ofSeconds(3);

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .build();
    private final ObjectMapper mapper = new ObjectMapper();

    public JsonNode fetchWeighingsOrDegrade(String licensePlate, LocalDate date) {
        String encodedPlate = URLEncoder.encode(licensePlate, StandardCharsets.UTF_8);
        String url = String.format(
                "%s/balanzas/pesajes?licensePlate=%s&date=%s",
                MocksConfig.baseUrl(),
                encodedPlate,
                date
        );

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(TIMEOUT)
                .header("Authorization", "Central " + System.getenv("SCALE_CLIENT_KEY"))
                .GET()
                .build();

        try {
            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                return mapper.readTree(response.body()).path("weighings");
            }
            LOG.log(Level.WARNING,
                    "[MODO DEGRADADO] Balanza respondio HTTP {0} para matricula {1}. Se continua sin bloqueo.",
                    new Object[]{response.statusCode(), licensePlate});
        } catch (Exception ex) {
            LOG.log(Level.WARNING,
                    "[MODO DEGRADADO] Timeout o fallo de red consultando balanza para " + licensePlate + ": " + ex.getMessage());
        }
        // Retorna arreglo vacío indicando operación en modo degradado
        return mapper.createArrayNode();
    }
}
```

### 2.3. Cómo probarlo desde el Panel Web (`/balanza`)
1. Abrí `http://localhost:8081/balanza`.
2. En **"2. Agregar Pesaje de Prueba"**, cargá un pesaje con exceso de peso para `ATP 1234` (por ejemplo `42000 kg`) y verificá que el componente central lo detecte al consultar.
3. En **"1. Configurar Comunicación y Modo Degradado"**, marcá **"Forzar caída de Balanzas (503)"** o poné `delayMs = 5000` (superando los `3000 ms` de timeout del EJB) y comprobá que WildFly registre el ingreso en **modo degradado** sin lanzar error `500` al usuario.

---

## 3. Conexión con el Módulo de Tracking (`TRACKING` — Tarea B10 y Cola JMS)

### 3.1. Flujo de Integración (Push: Mock $\rightarrow$ Central $\rightarrow$ JMS $\rightarrow$ MDB)

A diferencia de las balanzas, el módulo de tracking **inicia la comunicación** empujando eventos periódicos hacia el componente central:

```mermaid
sequenceDiagram
    participant UI as Panel /tracking (:8081)
    participant Worker as tracking.py (carga-mocks)
    participant REST as TrackingProducerResource (carga-web)
    participant Queue as JMS Queue (TrackingQueue)
    participant MDB as TrackingConsumerMdb (carga-ejb)
    participant DB as PostgreSQL (tracking_position)

    UI->>Worker: Iniciar simulador (o Enviar pulso manual)
    loop Cada N segundos (por vehículo)
        Worker->>REST: POST /carga-uy/api/nodos/tracking/posiciones (Authorization: Node + JSON)
        REST->>Queue: jmsContext.createProducer().send(trackingQueue, json)
        REST-->>Worker: 200 OK {"status": "SUCCESS"}
        Queue->>MDB: onMessage(TextMessage)
        MDB->>DB: INSERT INTO tracking_position (...)
    end
```

> [!IMPORTANT]
> **Context Root y autenticación de nodo:** La ingesta definitiva es `http://carga-app:8080/carga-uy/api/nodos/tracking/posiciones` y recibe `Authorization: Node <id>.<secreto>`. Configurá la credencial emitida para el nodo en `TRACKING_NODE_CREDENTIAL`; no uses un JWT de administrador.

### 3.2. Evolución de `TrackingConsumerMdb` para B10

Actualmente, [`TrackingConsumerMdb.java`](../carga-ejb/src/main/java/uy/cargauy/ejb/TrackingConsumerMdb.java) ya consume de `java:/jms/queue/TrackingQueue` e imprime el mensaje en consola. Para completar **B10**, basta con parsear el JSON que envía `tracking.py` y persistir la posición en `tracking_position`:

```java
// Ejemplo de lectura del JSON enviado por mocks/tracking.py dentro de TrackingConsumerMdb:
JsonNode root = objectMapper.readTree(payload);
long tripId = root.path("tripId").asLong();
long vehicleId = root.path("vehicleId").asLong();
long peripheralNodeId = root.path("peripheralNodeId").asLong(101L);
double latitude = root.path("latitude").asDouble();
double longitude = root.path("longitude").asDouble();
OffsetDateTime recordedAt = OffsetDateTime.parse(root.path("recordedAt").asText());
```

### 3.3. Cómo probarlo desde el Panel Web (`/tracking`)
1. Abrí `http://localhost:8081/tracking`.
2. Verificá que el **Endpoint de ingesta** apunte a `http://carga-app:8080/carga-uy/api/nodos/tracking/posiciones` y que `TRACKING_NODE_CREDENTIAL` esté configurada en `.env`.
3. Hacé clic en **"Enviar pulso ahora"** (o en **"Iniciar simulador periódico"**) y observá en la tabla **"3. Bitácora de Envíos Recientes"** la respuesta del central y los logs de `TrackingConsumerMdb`.

---

## 4. Conexión con el Módulo PDI / DNIC (`SOAP 1.1`)

### 4.1. Flujo de Integración (Pull: Central $\rightarrow$ Mock)

Cuando el componente central necesita validar los datos patronímicos de una cédula uruguaya (por ejemplo, al dar de alta un usuario/chofer o verificar que su documento esté vigente):

1. Envía una petición HTTP `POST` a `http://carga-mocks:8081/pdi/dnic` con cabecera `Content-Type: text/xml; charset=utf-8` y el cuerpo SOAP conteniendo `<dnic:documento>12345678</dnic:documento>`.
2. `mocks/pdi.py` extrae el documento, busca la persona en su catálogo en memoria y devuelve el sobre SOAP `<dnic:obtenerPersonaResponse>`.

### 4.2. Ejemplo de Cliente SOAP Liviano en `carga-ejb`

```java
package uy.cargauy.ejb;

import jakarta.ejb.Stateless;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

@Stateless
public class PdiSoapClientBean {

    private static final Duration TIMEOUT = Duration.ofSeconds(3);
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .build();

    public String consultarPersonaXml(String nationalId) throws Exception {
        String soapEnvelope = """
                <?xml version="1.0" encoding="UTF-8"?>
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:dnic="http://dnic.gub.uy/ws/">
                   <soapenv:Header/>
                   <soapenv:Body>
                      <dnic:obtenerPersona>
                         <dnic:documento>%s</dnic:documento>
                      </dnic:obtenerPersona>
                   </soapenv:Body>
                </soapenv:Envelope>
                """.formatted(nationalId);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(MocksConfig.baseUrl() + "/pdi/dnic"))
                .timeout(TIMEOUT)
                .header("Content-Type", "text/xml; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(soapEnvelope))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IllegalStateException("PDI no disponible (HTTP " + response.statusCode() + ")");
        }
        return response.body();
    }
}
```

### 4.3. Cómo probarlo desde el Panel Web (`/pdi`)
1. Abrí `http://localhost:8081/pdi`.
2. Usá el formulario **"2. Agregar / Editar Persona en el Catálogo DNIC"** para registrar cualquier cédula nueva que quieras probar desde el frontoffice/backoffice, o probá la cédula `11223344` que ya viene precargada con `<dnic:vigente>false</dnic:vigente>`.
3. Usá **"Probar Consulta SOAP desde el Panel"** para inspeccionar el XML exacto de respuesta antes de consumirlo desde Java.

---

## 5. Resumen de URLs Internas (Docker) vs Externas (Tu Navegador)

| Recurso | Desde tu PC (Navegador / Postman) | Desde `carga-app` (WildFly en Docker) |
|---|---|---|
| **Dashboard de Mocks** | `http://localhost:8081/` | `http://carga-mocks:8081/` |
| **API de Balanzas** | `http://localhost:8081/balanzas/pesajes` | `http://carga-mocks:8081/balanzas/pesajes` |
| **API SOAP de PDI** | `http://localhost:8081/pdi/dnic` | `http://carga-mocks:8081/pdi/dnic` |
| **Ingesta JMS de Tracking** | `http://localhost:8080/carga-uy/api/nodos/tracking/posiciones` | `http://carga-app:8080/carga-uy/api/nodos/tracking/posiciones` |
