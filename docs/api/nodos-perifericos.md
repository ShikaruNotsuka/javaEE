# Contrato de API: Nodos Periféricos (Balanzas y Tracking)

## 1. Descripción General

Este contrato define la interfaz, la dirección de comunicación y el formato de mensajes en inglés entre el Componente Central (`carga-app`) y los **Nodos Periféricos** (`peripheral_node` de tipo `SCALE` y `TRACKING`), así como el simulador de referencia en [`mocks/`](../../mocks/) (documentado en [`docs/MOCKS.md`](../MOCKS.md)).

### Quién inicia la comunicación

| Tipo de Nodo (`peripheral_node_type`) | Dirección | Iniciador | Protocolo | Comportamiento ante caída |
|---|---|---|---|---|
| **Balanza (`SCALE`)** | Central $\rightarrow$ Nodo (**Pull**) | El componente central consulta a la balanza al registrar o auditar un viaje/vehículo. | HTTP `GET /balanzas/pesajes` (JSON) | Si la balanza responde `503 Service Unavailable` o supera el *timeout*, el componente central opera en **modo degradado** (registra la contingencia sin bloquear el flujo del viaje). |
| **Tracking (`TRACKING`)** | Nodo $\rightarrow$ Central (**Push**) | El nodo periférico (o simulador) publica periódicamente las coordenadas GPS en ruta. | HTTP `POST` hacia el productor JMS de WildFly (`TrackingQueue`) | Si el envío falla o se omite por pérdida de señal, el nodo reintenta en el siguiente ciclo; los mensajes recibidos se procesan asincrónicamente en `TrackingConsumerMdb`. |

---

## 2. Nodo de Balanza (`SCALE`)

### 2.1. Consulta de Pesajes
- **Método y Ruta:** `GET /balanzas/pesajes`
- **Query Params:**
  - `licensePlate` (string, requerido; acepta alias `matricula`): Matrícula del vehículo (ej. `ATP 1234`, `ABC1234`).
  - `date` (string `YYYY-MM-DD`, opcional, por defecto hoy; acepta alias `fecha`): Fecha consultada. Si el formato no es `YYYY-MM-DD` válido, responde `400 Bad Request`.
  - `unit` (string `kg` | `tons`, opcional): Sobrescribe la unidad de `recordedWeight` para la consulta (por defecto usa `SCALE_UNIT`, `kg`). Si recibe un valor distinto de `kg` o `tons`, responde `400 Bad Request`.

### 2.2. Respuesta `200 OK`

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
    },
    {
      "peripheralNodeId": 2,
      "nodeType": "SCALE",
      "tollName": "Peaje Solís (Ruta Interbalnearia km 81)",
      "recordedAt": "2026-10-31T12:45:10Z",
      "recordedWeight": 24450,
      "axleWeightsKg": [5950, 9500, 9000]
    }
  ]
}
```

### 2.3. Respuesta en Caída / Modo Degradado (`503 Service Unavailable`)

```json
{
  "error": "Service Unavailable (Simulated Scale Outage)",
  "nodeType": "SCALE"
}
```

---

## 3. Nodo de Tracking (`TRACKING`)

### 3.1. Ingesta de Eventos y Posiciones GPS
- **Destino:** `POST /carga-uy/api/nodos/tracking/posiciones` (`TrackingIngestionResource`), que publica en la cola JMS `java:/jms/queue/TrackingQueue` según el [ADR 01](../adr/mensajeria-jms-vs-rabbitmq.md).

- **Autenticación:** credencial del nodo, en la cabecera `Authorization: Node <id>.<secreto>` (CU-14, ver la [sección 4](#4-autenticación-de-los-nodos-cu-14)). En el mock se configura con `TRACKING_NODE_CREDENTIAL`. No acepta el JWT de una persona, ni siquiera de un administrador, y el servidor no confía en `peripheralNodeId` del cuerpo.

- **Frecuencia:** Cada $N$ segundos por vehículo en viaje activo (configurable por variable de entorno `TRACKING_INTERVAL_SEC`, por defecto `5` segundos, o desde el panel web `http://localhost:8081/tracking`).

### 3.2. Estructura del Payload (`EventRegistrationDto` + Telemetría `tracking_position`)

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
      "description": "Actualización de posición GPS periódica"
    }
  ]
}
```
---


## 4. Autenticación de los nodos (CU-14)

Diseño completo en [`docs/decision-nodos.md`](../decision-nodos.md), sección 3 (opción A: credencial por nodo).

### 4.1. La credencial

- **Formato:** `<nodeId>.<secreto>`, por ejemplo `101.k3J9aZ_x-Q...`.
  - El secreto son 32 bytes aleatorios (`SecureRandom`) en Base64 URL, sin relleno: 43 caracteres.
- **Cómo se obtiene:** la genera el administrador al crear el nodo (`POST /admin/nodos`) o al regenerarla (`POST /admin/nodos/{id}/credencial`).
  - **Se muestra una sola vez**, en esa respuesta.
  - Si se pierde, se regenera, y la anterior deja de servir al instante.
- **Qué guarda el central:** solo el hash SHA-256 del secreto (`peripheral_node.credential_hash`), nunca el secreto.
- **Dónde se configura en el nodo:** como un secreto del equipo (variable de entorno o archivo protegido). Nunca va en el código ni en logs.

### 4.2. Cómo se envía

```http
POST /carga-uy/api/nodos/tracking/posiciones
Authorization: Node 101.k3J9aZ_x-Q...
Content-Type: application/json

{
  "licensePlate": "ATP 1234",
  "latitude": -34.8833,
  "longitude": -56.1667,
  "recordedAt": "2026-10-31T14:20:00-03:00"
}
```

- En Antel, **siempre por HTTPS**.
- El prefijo `Node` no distingue mayúsculas.
- **El nodo se toma de la credencial, nunca del cuerpo.** Si el JSON trae `peripheralNodeId`, se ignora.

### 4.3. Respuestas de autenticación

Todos los errores responden en JSON:

```json
{ "authenticated": false, "error": "INVALID_NODE_CREDENTIAL", "message": "Credencial de nodo inválida." }
```

| Situación | HTTP | `error` |
|---|---|---|
| Falta la cabecera, no empieza con `Node` (por ejemplo, un `Bearer`) o no tiene el formato `<id>.<secreto>` | 401 | `MISSING_NODE_CREDENTIAL` |
| El nodo no existe, no tiene credencial o el secreto no coincide. A propósito, no se distingue cuál de los casos fue | 401 | `INVALID_NODE_CREDENTIAL` |
| El nodo está desactivado. Solo se informa si el secreto era correcto | 401 | `NODE_DISABLED` |
| El nodo es de otro tipo que el que pide el endpoint (por ejemplo, una balanza que manda tracking) | 403 | `FORBIDDEN` |
| GPS por camión: la matrícula no es la del vehículo asignado al nodo, o el nodo no tiene vehículo asignado | 403 | `FORBIDDEN` |
| Credencial válida y datos correctos | 202 | (se encola en `TrackingQueue`) |

Si la autenticación es correcta, el central actualiza `peripheral_node.last_seen_at`. El backoffice lo usa para detectar nodos en silencio (sección 3.6 de la decisión).

### 4.4. Cómo se usa en el código (para quien agregue endpoints de nodo)

- Se marca el Resource (o el método) con `@NodeAuthenticated(PeripheralNodeType.TRACKING)` o `@NodeAuthenticated(PeripheralNodeType.SCALE)`.
- `NodeAuthenticationFilter` valida la credencial y deja un `NodePrincipal` en el `SecurityContext`. El Resource lo lee así:
  ```java
  if (securityContext.getUserPrincipal() instanceof NodePrincipal nodePrincipal) {
      AuthenticatedNode node = nodePrincipal.getNode();   // id, name, nodeType, vehicleId
  }
  ```
- `AuthenticationFilter` (JWT) saltea esos endpoints: un nodo nunca usa un JWT y una persona nunca usa una credencial de nodo.
- **No mezclar** endpoints de personas (`@RolesAllowed`) y de nodos (`@NodeAuthenticated`) en la misma clase. Si la clase tiene `@NodeAuthenticated`, el `@RolesAllowed` de sus métodos se ignora.
- Para generar o validar credenciales se usa `NodeCredentials` (`carga-common`): `newSecret()`, `hash()`, `format()`, `parse()` y `matches()`.

### 4.5. Prueba rápida (PowerShell)

```powershell
$base = "http://localhost:8080/carga-uy/api"
$cred = "<id>.<secreto>"   # la credencial que devolvió POST /admin/nodos

# Sin credencial -> 401 MISSING_NODE_CREDENTIAL
try { Invoke-RestMethod -Method Post "$base/nodos/tracking/posiciones" -ContentType 'application/json' -Body '{}' } catch { $_.ErrorDetails.Message }

# Con credencial -> 202
$body = @{ licensePlate = "ATP 1234"; latitude = -34.88; longitude = -56.16; recordedAt = (Get-Date).ToString("o") } | ConvertTo-Json
Invoke-RestMethod -Method Post "$base/nodos/tracking/posiciones" -ContentType 'application/json' `
  -Headers @{ Authorization = "Node $cred" } -Body $body
```