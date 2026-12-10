# Simulador de Nodos Periféricos y Sistemas Externos (`carga-mocks`)

Este documento describe la arquitectura, el diseño modular, los flujos de comunicación y el panel web interactivo del servicio **`carga-mocks`**, encargado de emular los **Nodos Periféricos** (Balanzas en ruta y Dispositivos de Tracking GPS) y los **Sistemas Externos** (PDI / DNIC por SOAP) dentro del ecosistema de **carga.uy**.

---

## 1. Propósito y Alcance

El contenedor `carga-mocks` (expuesto en el puerto `8081`) cumple tres objetivos fundamentales:

1. **Desacoplar el desarrollo y las pruebas de integración:** Permite que el Componente Central (`carga-app` en WildFly) consulte pesajes de balanzas, valide cédulas ante la PDI/DNIC y reciba telemetría GPS en tiempo real sin depender de hardware físico ni servicios gubernamentales externos.
2. **Evaluar resiliencia y modo degradado (B10 / B11):** Permite inyectar fallos controlados en caliente (caídas totales `503 Service Unavailable` / `soap:Fault`, latencia artificial en milisegundos y porcentaje de tasa de error) para verificar que el backend central degrade de forma elegante sin bloquear la operatoria.
3. **Panel de Control Web Interactivo:** Provee una interfaz web en `http://localhost:8081` dividida por dominio (`/balanza`, `/tracking`, `/pdi`) desde donde cualquier integrante del equipo puede configurar la comunicación emulada, editar los datos de prueba e iniciar o detener ráfagas de eventos durante las demos o pruebas de carga.

---

## 2. Arquitectura y Flujos de Comunicación en Docker

Dentro de [`docker-compose.yml`](../docker-compose.yml), `carga-app` y `carga-mocks` comparten la red bridge `carga-net`. La dirección en que se inicia la comunicación depende de la naturaleza de cada nodo periférico:

```mermaid
flowchart LR
  subgraph Browser["Navegador (Host PC)"]
    UI["Panel Web de Control<br/>http://localhost:8081<br/>(/balanza · /tracking · /pdi)"]
  end

  subgraph DockerNet["Red Docker (carga-net)"]
    subgraph Mocks["Contenedor: carga-mocks (:8081)"]
      Router["server.py<br/>(Router HTTP + UI)"]
      Balanza["balanza.py<br/>(Nodo SCALE)"]
      Tracking["tracking.py<br/>(Nodo TRACKING + Worker)"]
      PDI["pdi.py<br/>(Servicio SOAP DNIC)"]
    end

    subgraph Central["Contenedor: carga-app (:8080 WildFly)"]
      EJB["EJBs de Negocio<br/>(Modo Degradado / Fiscalización)"]
      RestTracking["Tracking Producer<br/>POST /carga-uy/api/nodos/tracking/posiciones"]
      JMS[("Cola JMS Artemis<br/>TrackingQueue")]
      MDB["TrackingConsumerMdb<br/>(@MessageDriven)"]
    end
  end

  UI <-->|"Configuración en vivo<br/>y datos de prueba"| Router
  Router --> Balanza & Tracking & PDI

  EJB -->|"1. PULL: GET /balanzas/pesajes<br/>(REST JSON)"| Balanza
  EJB -->|"2. PULL: POST /pdi/dnic<br/>(SOAP XML)"| PDI
  Tracking -->|"3. PUSH: POST periódico<br/>(Telemetría GPS JSON)"| RestTracking
  RestTracking --> JMS --> MDB
```

### Dirección de comunicación por componente

| Módulo | Tipo de Nodo | Dirección | Protocolo | Descripción |
|---|---|---|---|---|
| **Balanzas** (`balanza.py`) | `SCALE` (`peripheral_node`) | **Pull** (Central $\rightarrow$ Mock) | HTTP REST (`GET`) | El componente central consulta los pesajes registrados para un vehículo y fecha. Si el nodo demora o responde `503`, el central activa el **modo degradado**. |
| **Tracking** (`tracking.py`) | `TRACKING` (`peripheral_node`) | **Push** (Mock $\rightarrow$ Central) | HTTP `POST` $\rightarrow$ JMS (`TrackingQueue`) | Un hilo simulador (o disparo manual desde `/tracking`) publica posiciones GPS a lo largo de la ruta hacia el endpoint receptor de WildFly, que encola en Jakarta Messaging (Artemis) según el [ADR de mensajería](adr/mensajeria-jms-vs-rabbitmq.md). |
| **PDI / DNIC** (`pdi.py`) | Sistema Externo | **Pull** (Central $\rightarrow$ Mock) | SOAP 1.1 (`POST` XML) | El componente central consulta datos patronímicos por documento (`nationalId`). El mock parsea el XML entrante y responde con los datos de la persona o un `soap:Fault` si está en caída simulada. |

---

## 3. Estructura Modular en `mocks/`

El directorio [`mocks/`](../mocks/) se organiza separando responsabilidades por módulo:

```text
mocks/
├── Dockerfile          # Imagen python:3.11-alpine que copia todos los módulos y expone 8081
├── README.md           # Guía rápida de ejecución local, Docker y variables de entorno
├── server.py           # Servidor HTTP principal, ruteo, /health, /control/toggle-outage y vista raíz (/)
├── balanza.py          # Lógica, estado en memoria, datos de prueba, API REST y vista /balanza
├── tracking.py         # Worker en background, generador de rutas GPS, envíos al central y vista /tracking
└── pdi.py              # Catálogo de cédulas de prueba, parser/generador SOAP XML y vista /pdi
```

---

## 4. Paneles Web de Configuración y Emulación

Al levantar el entorno con Docker (o ejecutando `python mocks/server.py`), se puede acceder desde el navegador a:

### 4.1. Dashboard Principal (`/`)
- Muestra el estado global del servidor (`UP` / `OUTAGE`) y un resumen en tiempo real de los tres módulos.
- Permite activar o desactivar la caída global de todos los servicios con un clic y redirige a `/balanza`, `/tracking` y `/pdi`.

### 4.2. Panel de Balanzas (`/balanza`)
- **Configuración de comunicación emulada:**
  - `outage` (booleano): Fuerza respuesta `503 Service Unavailable`.
  - `delayMs` (entero): Simula latencia de red antes de responder (ideal para probar *timeouts* del EJB central).
  - `errorRate` ($0-100\%$): Probabilidad de fallo aleatorio por petición.
  - `unit` (`kg` | `tons`): Unidad reportada en las consultas.
- **Gestión de datos de prueba:**
  - Incluye nodos periféricos de tipo `SCALE` preconfigurados (ej. *Nodo #1 — Balanza Peaje Pando*, *Nodo #2 — Balanza Peaje Solís*, *Nodo #3 — Balanza Ruta 5 Paso de los Toros*) y pesajes para las matrículas de prueba (`ATP 1234`, `ABC1234`).
  - Permite **agregar nuevos registros de pesaje** desde el formulario web (indicando matrícula, fecha, nodo, peso total y pesos por eje) para probar excesos de peso y aperturas de expedientes de fiscalización.

### 4.3. Panel de Tracking (`/tracking`)
- **Simulador periódico en segundo plano (Worker):**
  - Botones para **Iniciar / Detener** el envío automático de posiciones GPS y botón para **Enviar pulso único inmediato**.
  - Configuración en vivo de:
    - `targetUrl`: URL de ingesta en el componente central (por defecto `http://carga-app:8080/carga-uy/api/nodos/tracking/posiciones`).
    - Cada camión simulado se autentica como su propio nodo (GPS por camión, CU-14): la credencial se toma de `TRACKING_NODE_CREDENTIALS` según la matrícula, o de `TRACKING_NODE_CREDENTIAL` si esa matrícula no tiene una propia, y se envía en `Authorization: Node <id>.<secreto>`. El panel muestra qué matrículas tienen credencial, pero no permite pegar ni muestra secretos.
    - `intervalSec`: Frecuencia de envío en segundos (ej. cada `5` seg).
    - `vehicleCount`: Cantidad de vehículos/viajes simultáneos a emular (sirve también para pruebas de carga/performance).
    - `errorRate`: Porcentaje de envíos omitidos o corruptos para simular pérdida de señal GPS.
- **Bitácora en vivo:** Muestra los últimos eventos enviados al componente central y el código de respuesta HTTP devuelto por WildFly.

### 4.4. Panel de PDI / DNIC (`/pdi`)
- **Configuración de resiliencia SOAP:** Permite simular caída (`503` con `<soap:Fault>`), latencia en milisegundos y tasa de error.
- **Catálogo de personas de prueba:**
  - Pre-cargado con los documentos de los usuarios de prueba del sistema (`12345678`, `87654321`, `45678901`, `11223344`).
  - Formulario para **agregar o modificar personas por cédula** (nombres, apellidos, fecha de nacimiento, nacionalidad y estado `vigente`) y un probador integrado de peticiones SOAP.

---

## 5. Contratos de API y Formato de Mensajes (Nombres en Inglés)

Siguiendo el acuerdo del equipo de utilizar nombres de campos JSON en inglés (manteniendo compatibilidad retroactiva con los parámetros anteriores), los módulos exponen los siguientes contratos:

### 5.1. Balanzas (`GET /balanzas/pesajes`)

El central envía `Authorization: Central <clave>`, donde `SCALE_CLIENT_KEY` se configura tanto en `carga-app` como en `carga-mocks`. El mock responde `401` si falta o no coincide la clave. En ese caso el central registra el rechazo y conserva el modo degradado.

- **Parámetros de consulta (Query Params):**
  - `licensePlate` (o alias `matricula`, por defecto `ATP 1234`)
  - `date` (o alias `fecha`, por defecto la fecha actual `YYYY-MM-DD`; devuelve `400` si el formato es inválido)
  - `unit` (`kg` | `tons`, opcional; sobrescribe la unidad configurada en el módulo)
- **Respuesta `200 OK`:**

```json
{
  "licensePlate": "ATP 1234",
  "date": "2026-10-31",
  "unit": "kg",
  "weighings": [
    {
      "peripheralNodeId": 1,
      "nodeType": "SCALE",
      "tollName": "Peaje Pando (Ruta Interbalnearia km 32)",
      "recordedAt": "2026-10-31T10:15:30Z",
      "recordedWeight": 24500,
      "axleWeightsKg": [6000, 9500, 9000]
    }
  ]
}
```
*(Nota: también se incluyen los alias legados `matricula`, `fecha` y `pesajes` en el payload para no romper clientes existentes durante la transición).*

### 5.2. Tracking (`POST` saliente hacia el Componente Central)

Cada pulso del simulador de tracking envía un JSON compatible tanto con el contrato [`docs/api/nodos-perifericos.md`](api/nodos-perifericos.md) (`EventRegistrationDto`) como con las columnas de la tabla `tracking_position`:

```json
{
  "tripId": 1,
  "vehicleId": 1,
  "licensePlate": "ATP 1234",
  "peripheralNodeId": 101,
  "nodeType": "TRACKING",
  "latitude": -34.8833,
  "longitude": -56.1667,
  "recordedAt": "2026-10-31T14:20:00-03:00",
  "events": [
    {
      "type": "LOCATION_UPDATE",
      "eventAt": "2026-10-31T14:20:00-03:00",
      "payloadValue": "-34.8833,-56.1667",
      "description": "Actualización de posición GPS periódica (Nodo #101)"
    }
  ]
}
```

### 5.3. PDI / DNIC (`POST /pdi/dnic`)

Recibe un sobre SOAP (`<soapenv:Envelope>`) buscando el tag `<documento>` o `<dnic:documento>` (si no se envía, devuelve el documento `12345678` por defecto) y responde:

```xml
<?xml version="1.0" encoding="UTF-8"?>
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:dnic="http://dnic.gub.uy/ws/">
   <soapenv:Header/>
   <soapenv:Body>
      <dnic:obtenerPersonaResponse>
         <dnic:persona>
            <dnic:documento>12345678</dnic:documento>
            <dnic:primerNombre>Carlos</dnic:primerNombre>
            <dnic:primerApellido>Rodríguez</dnic:primerApellido>
            <dnic:fechaNacimiento>1985-04-12</dnic:fechaNacimiento>
            <dnic:nacionalidad>Uruguaya</dnic:nacionalidad>
            <dnic:vigente>true</dnic:vigente>
         </dnic:persona>
      </dnic:obtenerPersonaResponse>
   </soapenv:Body>
</soapenv:Envelope>
```

---

## 6. Variables de Entorno Soportadas

El contenedor `carga-mocks` puede iniciar con parámetros preconfigurados mediante variables de entorno (todas modificables luego en caliente desde la UI web):

| Variable | Valor por defecto | Descripción |
|---|---|---|
| `MOCKS_PORT` | `8081` | Puerto HTTP en el que escucha el servidor de mocks. |
| `SCALE_DELAY_MS` | `0` | Demora artificial inicial (ms) en respuestas de balanza. |
| `SCALE_ERROR_RATE` | `0` | Porcentaje inicial ($0-100$) de errores `503` en balanza. |
| `SCALE_UNIT` | `kg` | Unidad de peso (`kg` o `tons`). |
| `SCALE_CLIENT_KEY` | *(vacío)* | Clave compartida de desarrollo que el central envía a balanzas como `Authorization: Central <clave>`. |
| `CENTRAL_TRACKING_URL` | `http://carga-app:8080/carga-uy/api/nodos/tracking/posiciones` | Endpoint del componente central donde publica el simulador de tracking. |
| `TRACKING_NODE_CREDENTIAL` | *(vacío)* | Credencial `<id>.<secreto>` del nodo de tracking, enviada como `Authorization: Node <id>.<secreto>`. Ver `scripts/dev/seed-nodes.sql` para la credencial local de desarrollo. |
| `TRACKING_NODE_CREDENTIALS` | *(vacío)* | Una credencial por camión: `MATRÍCULA=<id>.<secreto>`, separadas por `;` (por ejemplo `ATP 1234=101.…;ABC1234=102.…`). Tiene prioridad sobre `TRACKING_NODE_CREDENTIAL`. Las de desarrollo están en `scripts/dev/seed-nodes.sql`. |
| `TRACKING_INTERVAL_SEC` | `5` | Segundos entre envíos del simulador de tracking. |
| `TRACKING_VEHICLE_COUNT` | `2` | Cantidad de vehículos en ruta emulados simultáneamente. |
| `TRACKING_ERROR_RATE` | `0` | Porcentaje ($0-100$) de fallos simulados en el envío de tracking. |
| `TRACKING_AUTO_START` | `false` | Si es `true`, el hilo de tracking arranca automáticamente al levantar el contenedor. |
| `PDI_DELAY_MS` | `0` | Demora artificial inicial (ms) en consultas SOAP a la PDI. |
| `PDI_ERROR_RATE` | `0` | Porcentaje inicial ($0-100$) de fallos `soap:Fault` en la PDI. |

---

## 7. Cómo levantar y probar con Docker

1. Levantar la infraestructura habitual:
   ```bash
   docker compose up -d --build carga-mocks
   ```
2. Abrir en el navegador `http://localhost:8081` para acceder al Dashboard general, o ir directamente a:
   - `http://localhost:8081/balanza`
   - `http://localhost:8081/tracking`
   - `http://localhost:8081/pdi`
3. Cualquier cambio de estado (simular corte de servicio, agregar un pesaje con sobrepeso o iniciar el emulador de tracking) impacta de inmediato en las llamadas que realiza `carga-app` dentro de la red de Docker.
