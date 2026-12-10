"""
Módulo de Emulación de Nodos Periféricos de Tracking GPS (TRACKING).
- Comunicación PUSH: Publica posiciones periódicas hacia el Componente Central
  (endpoint de ingesta en WildFly: POST /carga-uy/api/nodos/tracking/posiciones).
- Panel de configuración y disparo manual/automático: GET /tracking
"""

from datetime import datetime, timezone
import html
import json
import os
import random
import threading
import time
import urllib.error
import urllib.request
import uuid
from ui import render_page
from collections import deque

TRACKING_NODES = [
    {
        "peripheralNodeId": 101,
        "name": "GPS Tracker Scania R450 (Ruta 1 MVD -> Colonia)",
        "vehicleId": 1,
        "licensePlate": "ATP 1234",
        "tripId": 1,
        "waypoints": [
            (-34.8833, -56.1667, "Puerto de Montevideo (Salida)"),
            (-34.7611, -56.3775, "Santiago Vázquez / Puente Río Santa Lucía"),
            (-34.6750, -56.6180, "Libertad (Ruta 1 km 52)"),
            (-34.3375, -57.2314, "Rosario (Ruta 1 km 130)"),
            (-34.4626, -57.8398, "Colonia del Sacramento (Destino)"),
        ],
    },
    {
        "peripheralNodeId": 102,
        "name": "GPS Tracker Actros 2640 (Ruta 5 MVD -> Durazno)",
        "vehicleId": 2,
        "licensePlate": "ABC1234",
        "tripId": 2,
        "waypoints": [
            (-34.8335, -56.2201, "Acceso Norte Montevideo (Ruta 5)"),
            (-34.5228, -56.2778, "Canelones (Ruta 5 km 46)"),
            (-34.0956, -56.2142, "Florida (Ruta 5 km 98)"),
            (-33.3806, -56.5236, "Durazno (Ruta 5 km 183)"),
        ],
    },
    {
        "peripheralNodeId": 103,
        "name": "GPS Tracker Volvo FH (Ruta Interbalnearia MVD -> Maldonado)",
        "vehicleId": 3,
        "licensePlate": "STP 9080",
        "tripId": 3,
        "waypoints": [
            (-34.8581, -56.0164, "Peaje Pando (Ruta Interbalnearia)"),
            (-34.7731, -55.5769, "Parque del Plata"),
            (-34.7914, -55.3911, "Peaje Solís"),
            (-34.9000, -54.9500, "Maldonado (Destino)"),
        ],
    },
]

def _normalize_plate(plate) -> str:
    """Igual que el central (upper(trim(...))): 'abc1234 ' y 'ABC1234' son el mismo camión."""
    return str(plate or "").strip().upper()


def _parse_node_credentials(raw: str) -> dict:
    """TRACKING_NODE_CREDENTIALS="ATP 1234=101.xxx;ABC1234=102.yyy" -> {"ATP 1234": "101.xxx", ...}.
    Un GPS por camión (CU-14): cada matrícula se autentica con la credencial de su propio nodo."""
    credentials = {}
    for item in (raw or "").split(";"):
        plate, separator, credential = item.partition("=")
        if separator and plate.strip() and credential.strip():
            credentials[_normalize_plate(plate)] = credential.strip()
    return credentials


CONFIG = {
    "running": os.environ.get("TRACKING_AUTO_START", "false").lower() in ("true", "1", "yes"),
    "targetUrl": os.environ.get(
        "CENTRAL_TRACKING_URL",
        "http://carga-app:8080/carga-uy/api/nodos/tracking/posiciones",
    ),
    # Credencial por defecto: se usa para las matrículas que no aparecen en nodeCredentials
    "nodeCredential": os.environ.get("TRACKING_NODE_CREDENTIAL", "").strip(),
    "nodeCredentials": _parse_node_credentials(os.environ.get("TRACKING_NODE_CREDENTIALS", "")),
    "intervalSec": max(1, int(os.environ.get("TRACKING_INTERVAL_SEC", "5"))),
    "vehicleCount": max(1, min(20, int(os.environ.get("TRACKING_VEHICLE_COUNT", "2")))),
    "errorRate": max(0, min(100, int(os.environ.get("TRACKING_ERROR_RATE", "0")))),
}

_LOCK = threading.Lock()
_STEP_COUNTERS = {node["peripheralNodeId"]: 0 for node in TRACKING_NODES}
_SENT_LOG = []  # Últimos 25 envíos
_TOTAL_SENT = 0
_TOTAL_ERRORS = 0

# CU-15b: posiciones que el central no recibió (caído, timeout o 5xx), en orden de captura
RETRY_MAX = max(1, int(os.environ.get("TRACKING_RETRY_MAX", "1000")))
_PENDING = deque()
_TOTAL_DISCARDED = 0          # descartadas por llegar al tope
_LAST_FAILURE = 0.0           # momento (time.monotonic) del último fallo del central
_SEND_LOCK = threading.Lock() # un envío a la vez: así se mantiene el orden


def _iso_now() -> str:
    return datetime.now(timezone.utc).astimezone().isoformat(timespec="seconds")


def _credential_for(plate) -> str:
    """La credencial del GPS de ese camión, o la credencial por defecto si no tiene una propia."""
    return CONFIG.get("nodeCredentials", {}).get(_normalize_plate(plate)) or CONFIG.get("nodeCredential", "").strip()


def _credentials_summary() -> str:
    """Para el panel: qué camiones simulados tienen credencial, sin mostrar secretos."""
    return " · ".join(
        f"{node['licensePlate']} {'✓' if _credential_for(node['licensePlate']) else '✗'}"
        for node in TRACKING_NODES
    )


def _credential_node_id(credential: str) -> int | None:
    node_id, separator, secret = credential.partition(".")
    if not separator or not node_id.isdigit() or not secret:
        return None
    return int(node_id)


def build_tracking_payload(
    trip_id: int,
    vehicle_id: int,
    license_plate: str,
    peripheral_node_id: int,
    latitude: float,
    longitude: float,
    description: str,
) -> dict:
    now_str = _iso_now()
    return {
        "tripId": trip_id,
        "vehicleId": vehicle_id,
        "licensePlate": license_plate,
        "peripheralNodeId": peripheral_node_id,
        "nodeType": "TRACKING",
        "latitude": round(latitude, 6),
        "longitude": round(longitude, 6),
        "recordedAt": now_str,
        "events": [
            {
                "type": "LOCATION_UPDATE",
                "eventAt": now_str,
                "payloadValue": f"{round(latitude, 6)},{round(longitude, 6)}",
                "description": description,
            }
        ],
    }


def _entry(payload: dict, status: str, http_code: int, response: str,
           retriable: bool = False, correlation_id: str = None) -> dict:
    return {
        "timestamp": _iso_now(),
        "status": status,
        "httpCode": http_code,
        "licensePlate": payload.get("licensePlate"),
        "tripId": payload.get("tripId"),
        "coords": f"{payload.get('latitude')}, {payload.get('longitude')}",
        "response": response,
        "retriable": retriable,
        "correlationId": correlation_id,
    }


def _log(entry: dict, delivered) -> dict:
    """Registra en la bitácora. delivered: True cuenta como enviado, False como fallo, None no cuenta."""
    global _TOTAL_SENT, _TOTAL_ERRORS
    with _LOCK:
        if delivered is True:
            _TOTAL_SENT += 1
        elif delivered is False:
            _TOTAL_ERRORS += 1
        _SENT_LOG.insert(0, entry)
        del _SENT_LOG[25:]
    return entry


def _post_to_central(payload: dict, is_retry: bool = False) -> dict:
    """Un POST al central. retriable=True si vale la pena reintentar (caído, timeout o 5xx)."""
    body_bytes = json.dumps(payload).encode("utf-8")
    correlation_id = str(uuid.uuid4())
    headers = {
        "Content-Type": "application/json",
        "X-Correlation-ID": correlation_id
    }
    
    credential = _credential_for(payload.get("licensePlate"))
    if credential:
        node_id = _credential_node_id(credential)
        if node_id is not None:
            payload["peripheralNodeId"] = node_id
            body_bytes = json.dumps(payload).encode("utf-8")
        headers["Authorization"] = f"Node {credential}"

    req = urllib.request.Request(CONFIG["targetUrl"], data=body_bytes, headers=headers, method="POST")
    try:
        with urllib.request.urlopen(req, timeout=4.0) as resp:
            resp_text = resp.read().decode("utf-8", errors="ignore")
            status = "DELIVERED (reintento)" if is_retry else "DELIVERED"
            return _log(_entry(payload, status, resp.getcode(), resp_text[:180], correlation_id=correlation_id), True)
    except urllib.error.HTTPError as exc:
        err_body = exc.read().decode("utf-8", errors="ignore")
        # 5xx: problema transitorio del central -> reintentar. 4xx: el pedido es inválido -> no se reintenta
        return _log(_entry(payload, f"HTTP {exc.code}", exc.code, err_body[:180] or str(exc.reason), retriable=exc.code >= 500, correlation_id=correlation_id), False)
    except Exception as exc:
        # Central caído o sin respuesta (conexión rechazada, timeout)
        return _log(_entry(payload, "CONNECTION_ERROR", 0, str(exc), retriable=True, correlation_id=correlation_id), False)


def _enqueue(payload: dict, failed_entry: dict = None) -> dict:
    """Guarda la posición para reenviarla. Si se llega al tope, se descarta la más vieja.
    Si viene failed_entry (el intento que acaba de fallar), se marca esa fila en vez de agregar otra."""
    global _TOTAL_DISCARDED
    with _LOCK:
        if len(_PENDING) >= RETRY_MAX:
            _PENDING.popleft()
            _TOTAL_DISCARDED += 1
        _PENDING.append(payload)
        pending, discarded = len(_PENDING), _TOTAL_DISCARDED
        if failed_entry is not None:
            failed_entry["response"] = f"{failed_entry['response'][:120]} · encolada ({pending} en cola)"
    print(f"[carga-mocks][tracking] Central sin respuesta: {pending} posiciones pendientes "
          f"(tope {RETRY_MAX}, descartadas {discarded})", flush=True)
    if failed_entry is not None:
        return failed_entry
    return _log(_entry(payload, "QUEUED", 0, f"Pendiente de reenvío ({pending} en cola)"), None)


def _flush_pending() -> bool:
    """Reenvía las pendientes en orden. Se detiene en la primera que falle. True si la cola quedó vacía."""
    global _LAST_FAILURE
    while True:
        with _LOCK:
            if not _PENDING:
                return True
            payload = _PENDING[0]
        entry = _post_to_central(payload, is_retry=True)
        if entry["retriable"]:
            _LAST_FAILURE = time.monotonic()
            return False
        with _LOCK:
            _PENDING.popleft()  # entregada (o rechazada con 4xx, que no tiene sentido reintentar)
            pending = len(_PENDING)
        print(f"[carga-mocks][tracking] Posición reenviada: quedan {pending} pendientes", flush=True)


def _signal_loss(payload: dict):
    """Pérdida de señal simulada (errorRate): la posición nunca se capturó, así que no se reintenta."""
    if CONFIG["errorRate"] > 0 and random.randint(1, 100) <= CONFIG["errorRate"]:
        return _entry(payload, "DROPPED (Simulated Signal Loss)", 0,
                      f"Omitido por tasa de error simulada ({CONFIG['errorRate']}%)")
    return None


def send_payload_to_central(payload: dict) -> dict:
    """Envía una posición. CU-15b: si hay pendientes, primero se reenvían en orden; si el central
    no responde, la posición queda en la cola local para el próximo intento."""
    global _LAST_FAILURE
    lost = _signal_loss(payload)
    if lost:
        return _log(lost, False)

    with _SEND_LOCK:
        if _PENDING:
            # Si el central falló hace menos de un intervalo, no se insiste: evita esperar un timeout por cada vehículo
            if time.monotonic() - _LAST_FAILURE < CONFIG["intervalSec"] or not _flush_pending():
                return _enqueue(payload)

        entry = _post_to_central(payload)
        if entry["retriable"]:
            _LAST_FAILURE = time.monotonic()
            _enqueue(payload, failed_entry=entry)
        return entry


def _emit_cycle():
    """Genera y envía una posición por cada vehículo configurado en vehicleCount."""
    count = CONFIG["vehicleCount"]
    for idx in range(count):
        base_node = TRACKING_NODES[idx % len(TRACKING_NODES)]
        node_id = base_node["peripheralNodeId"] + (idx // len(TRACKING_NODES)) * 10
        waypoints = base_node["waypoints"]
        step = _STEP_COUNTERS.get(base_node["peripheralNodeId"], 0)
        lat, lng, place = waypoints[step % len(waypoints)]
        _STEP_COUNTERS[base_node["peripheralNodeId"]] = step + 1

        # Pequeña variación para múltiples vehículos en la misma ruta
        jitter = (idx // len(TRACKING_NODES)) * 0.002
        payload = build_tracking_payload(
            trip_id=base_node["tripId"] + idx,
            vehicle_id=base_node["vehicleId"] + idx,
            license_plate=base_node["licensePlate"] if idx < len(TRACKING_NODES) else f"TRK {1000 + idx}",
            peripheral_node_id=node_id,
            latitude=lat + jitter,
            longitude=lng + jitter,
            description=f"Posición GPS en {place} (Nodo #{node_id})",
        )
        send_payload_to_central(payload)


def _worker_loop():
    while True:
        if CONFIG["running"]:
            try:
                _emit_cycle()
            except Exception as exc:
                print(f"[carga-mocks][tracking] Error en ciclo de tracking: {exc}")
        time.sleep(max(1, CONFIG["intervalSec"]))


_WORKER_THREAD = None


def ensure_worker_started():
    global _WORKER_THREAD
    if _WORKER_THREAD is None:
        _WORKER_THREAD = threading.Thread(target=_worker_loop, daemon=True, name="tracking-simulator")
        _WORKER_THREAD.start()


def get_status():
    with _LOCK:
        safe_config = dict(CONFIG)
        safe_config.pop("nodeCredential", None)
        safe_config.pop("nodeCredentials", None)
        safe_config["hasNodeCredential"] = bool(CONFIG.get("nodeCredential") or CONFIG.get("nodeCredentials"))
        safe_config["credentialPlates"] = sorted(CONFIG.get("nodeCredentials", {}))
        return {
            "module": "tracking",
            "nodeType": "TRACKING",
            "config": safe_config,
            "totalSent": _TOTAL_SENT,
            "totalErrors": _TOTAL_ERRORS,
            "recentEvents": list(_SENT_LOG[:10]),
            "pendingCount": len(_PENDING),
            "retryMax": RETRY_MAX,
            "discardedCount": _TOTAL_DISCARDED,
        }


def update_config(params: dict):
    action = params.get("action", "")
    if action == "clear_log":
        with _LOCK:
            _SENT_LOG.clear()
        return

    interval_sec = CONFIG["intervalSec"]
    vehicle_count = CONFIG["vehicleCount"]
    error_rate = CONFIG["errorRate"]

    if "intervalSec" in params and str(params["intervalSec"]).strip() != "":
        interval_sec = max(1, min(300, int(params["intervalSec"])))
    if "vehicleCount" in params and str(params["vehicleCount"]).strip() != "":
        vehicle_count = max(1, min(50, int(params["vehicleCount"])))
    if "errorRate" in params and str(params["errorRate"]).strip() != "":
        error_rate = max(0, min(100, int(params["errorRate"])))

    if "targetUrl" in params and str(params["targetUrl"]).strip():
        CONFIG["targetUrl"] = str(params["targetUrl"]).strip()
    CONFIG["intervalSec"] = interval_sec
    CONFIG["vehicleCount"] = vehicle_count
    CONFIG["errorRate"] = error_rate

    if action == "start":
        CONFIG["running"] = True
    elif action == "stop":
        CONFIG["running"] = False


def send_manual_pulse(params: dict) -> dict:
    trip_id = int(params.get("tripId") or 1)
    vehicle_id = int(params.get("vehicleId") or 1)
    plate = (params.get("licensePlate") or "ATP 1234").strip()
    node_id = int(params.get("peripheralNodeId") or 101)
    lat = float(params.get("latitude") or -34.8833)
    lng = float(params.get("longitude") or -56.1667)
    desc = (params.get("description") or "Pulso GPS manual desde panel /tracking").strip()

    payload = build_tracking_payload(
        trip_id=trip_id,
        vehicle_id=vehicle_id,
        license_plate=plate,
        peripheral_node_id=node_id,
        latitude=lat,
        longitude=lng,
        description=desc,
    )
    return send_payload_to_central(payload)


def render_tracking_page(global_outage: bool) -> bytes:
    is_running = CONFIG["running"]
    status_badge = (
        '<span class="badge badge-up">SIMULADOR ACTIVO (ENVIANDO)</span>'
        if is_running
        else '<span class="badge badge-warn">SIMULADOR DETENIDO (MODO MANUAL)</span>'
    )

    with _LOCK:
        logs_snapshot = list(_SENT_LOG)
        sent_count = _TOTAL_SENT
        err_count = _TOTAL_ERRORS
        pending = len(_PENDING)

    log_rows = []
    for item in logs_snapshot:
        status = item["status"]
        badge_cls = "badge-up" if status.startswith("DELIVERED") else ("badge-warn" if status == "QUEUED" else "badge-down")
        corr_id = item.get("correlationId") or "N/A"
        log_rows.append(f"""
        <tr>
          <td>{html.escape(item['timestamp'])}<br><small class="muted">Corr ID: {html.escape(corr_id[:8])}...</small></td>
          <td><span class="badge {badge_cls}">{html.escape(item['status'])}</span></td>
          <td><strong>{html.escape(str(item['licensePlate']))}</strong> (Viaje #{item['tripId']})</td>
          <td><code>{html.escape(item['coords'])}</code></td>
          <td><code>{html.escape(item['response'])}</code></td>
        </tr>
        """)
    if not log_rows:
        log_rows.append('<tr><td colspan="5" class="muted">Todavía no se enviaron pulsos de tracking en esta sesión.</td></tr>')

    sample_payload = build_tracking_payload(
        trip_id=1,
        vehicle_id=1,
        license_plate="ATP 1234",
        peripheral_node_id=101,
        latitude=-34.8833,
        longitude=-56.1667,
        description="Actualización de posición GPS periódica (Nodo #101)",
    )

    body = f"""
    <div class="card">
      <div class="actions-bar" style="justify-content: space-between;">
        <div>
          <h2>Módulo de Tracking GPS en Ruta (<code>peripheral_node: TRACKING</code>)</h2>
          <p class="muted" style="margin:0;">
            Comunicación <strong>PUSH</strong>: Publica posiciones hacia el Componente Central (<code>{html.escape(CONFIG['targetUrl'])}</code> &rarr; Cola JMS <code>TrackingQueue</code> con <code>X-Correlation-ID</code>).
          </p>
        </div>
        {status_badge}
      </div>
    </div>

    <div class="grid">
      <div class="card">
        <h3>1. Simulador Automático de Flota (Worker)</h3>
        <p class="muted">
          Enviados con éxito: <strong>{sent_count}</strong> · Fallos/Omitidos: <strong>{err_count}</strong>
          · Pendientes de reenvío: <strong>{pending}</strong> (tope {RETRY_MAX})
        </p>
        <form method="POST" action="/tracking/config">
          <div style="margin-bottom: 0.85rem;">
            <label for="targetUrl">Endpoint de ingesta en el Componente Central</label>
            <input type="text" id="targetUrl" name="targetUrl" value="{html.escape(CONFIG['targetUrl'])}" required>
          </div>
          <div style="margin-bottom: 0.85rem;">
            Credenciales de nodo: <strong>{html.escape(_credentials_summary())}</strong>
            (<code>TRACKING_NODE_CREDENTIALS</code> por camión, o <code>TRACKING_NODE_CREDENTIAL</code> para todos, en <code>.env</code>)
          </div>
          <div class="form-row">
            <div>
              <label for="intervalSec">Frecuencia (segundos)</label>
              <input type="number" id="intervalSec" name="intervalSec" min="1" max="300" value="{CONFIG['intervalSec']}">
            </div>
            <div>
              <label for="vehicleCount">Cantidad de vehículos</label>
              <input type="number" id="vehicleCount" name="vehicleCount" min="1" max="50" value="{CONFIG['vehicleCount']}">
            </div>
            <div>
              <label for="errorRate">Pérdida de señal (%)</label>
              <input type="number" id="errorRate" name="errorRate" min="0" max="100" value="{CONFIG['errorRate']}">
            </div>
          </div>
          <div class="actions-bar">
            <button type="submit" name="action" value="save" class="btn">Guardar parámetros</button>
            {
              '<button type="submit" name="action" value="stop" class="btn btn-danger">Detener simulador</button>'
              if is_running
              else '<button type="submit" name="action" value="start" class="btn btn-success">Iniciar simulador periódico</button>'
            }
          </div>
        </form>
      </div>

      <div class="card">
        <h3>2. Enviar Pulso GPS Manual</h3>
        <p class="muted">Dispara inmediatamente un mensaje de geolocalización hacia el servidor central.</p>
        <form method="POST" action="/tracking/send-once">
          <div class="form-row">
            <div>
              <label for="tripId">ID de Viaje (<code>tripId</code>)</label>
              <input type="number" id="tripId" name="tripId" value="1" min="1" required>
            </div>
            <div>
              <label for="vehicleId">ID de Vehículo (<code>vehicleId</code>)</label>
              <input type="number" id="vehicleId" name="vehicleId" value="1" min="1" required>
            </div>
            <div>
              <label for="licensePlate">Matrícula</label>
              <input type="text" id="licensePlate" name="licensePlate" value="ATP 1234" required>
            </div>
          </div>
          <div class="form-row">
            <div>
              <label for="peripheralNodeId">Nodo (<code>peripheralNodeId</code>)</label>
              <input type="number" id="peripheralNodeId" name="peripheralNodeId" value="101" required>
            </div>
            <div>
              <label for="latitude">Latitud</label>
              <input type="text" id="latitude" name="latitude" value="-34.7611" required>
            </div>
            <div>
              <label for="longitude">Longitud</label>
              <input type="text" id="longitude" name="longitude" value="-56.3775" required>
            </div>
          </div>
          <div style="margin-bottom: 0.85rem;">
            <label for="description">Descripción del evento</label>
            <input type="text" id="description" name="description" value="Paso por control Ruta 1 km 23 (Puente Santa Lucía)">
          </div>
          <button type="submit" class="btn btn-success">Enviar pulso ahora</button>
        </form>
      </div>
    </div>

    <div class="card">
      <div class="actions-bar" style="justify-content: space-between; margin-bottom: 0.6rem;">
        <h3 style="margin:0;">3. Bitácora de Envíos Recientes al Componente Central</h3>
        <form method="POST" action="/tracking/config" style="margin:0;">
          <button type="submit" name="action" value="clear_log" class="btn btn-secondary">Limpiar bitácora</button>
        </form>
      </div>
      <table>
        <thead>
          <tr>
            <th>Fecha / Hora</th>
            <th>Estado</th>
            <th>Vehículo / Viaje</th>
            <th>Coordenadas</th>
            <th>Respuesta de <code>carga-app</code></th>
          </tr>
        </thead>
        <tbody>
          {"".join(log_rows)}
        </tbody>
      </table>
    </div>

    <div class="card">
      <h3>4. Estructura del Payload JSON Enviado (<code>EventRegistrationDto</code> + Telemetría)</h3>
      <pre><code>{html.escape(json.dumps(sample_payload, indent=2, ensure_ascii=False))}</code></pre>
    </div>
    """
    return render_page("Tracking GPS (TRACKING)", "tracking", body, global_outage)


def run_load_test(total_requests=100, max_concurrency=15, target_url=None, node_credential=None):
    """Ejecuta una prueba de carga concurrente (P1) sobre el endpoint de ingesta de tracking."""
    if not target_url:
        target_url = CONFIG["targetUrl"]
    if not node_credential:
        node_credential = _credential_for("ATP 1234") or "101.secretgps123"

    success_count = 0
    error_count = 0
    latencies = []
    global_start = time.time()

    import concurrent.futures

    def send_pulse(index):
        correlation_id = str(uuid.uuid4())
        headers = {
            "Content-Type": "application/json",
            "Authorization": f"Node {node_credential}",
            "X-Correlation-ID": correlation_id
        }
        payload = {
            "tripId": 1 + (index % 5),
            "vehicleId": 1 + (index % 3),
            "licensePlate": f"ATP {1234 + (index % 10)}",
            "peripheralNodeId": 101,
            "nodeType": "TRACKING",
            "latitude": -34.8833 + (index * 0.0001),
            "longitude": -56.1667 + (index * 0.0001),
            "recordedAt": datetime.now(timezone.utc).astimezone().isoformat(timespec="seconds"),
            "events": [
                {
                    "type": "LOCATION_UPDATE",
                    "eventAt": datetime.now(timezone.utc).astimezone().isoformat(timespec="seconds"),
                    "payloadValue": "-34.8833,-56.1667",
                    "description": f"Carga P1 #{index}"
                }
            ]
        }

        start_time = time.time()
        try:
            body_bytes = json.dumps(payload).encode("utf-8")
            req = urllib.request.Request(target_url, data=body_bytes, headers=headers, method="POST")
            with urllib.request.urlopen(req, timeout=5.0) as resp:
                duration = (time.time() - start_time) * 1000
                return resp.getcode(), duration
        except urllib.error.HTTPError as exc:
            duration = (time.time() - start_time) * 1000
            return exc.code, duration
        except Exception:
            duration = (time.time() - start_time) * 1000
            return 0, duration

    with concurrent.futures.ThreadPoolExecutor(max_workers=max_concurrency) as executor:
        futures = [executor.submit(send_pulse, i) for i in range(total_requests)]
        for future in concurrent.futures.as_completed(futures):
            status_code, latency = future.result()
            latencies.append(latency)
            if status_code in (200, 201, 204):
                success_count += 1
            else:
                error_count += 1

    total_time = time.time() - global_start
    avg_latency = sum(latencies) / len(latencies) if latencies else 0

    return {
        "totalRequests": total_requests,
        "concurrency": max_concurrency,
        "totalTimeSec": round(total_time, 2),
        "successCount": success_count,
        "errorCount": error_count,
        "avgLatencyMs": round(avg_latency, 2),
        "throughput": round(total_requests / total_time, 2) if total_time > 0 else 0
    }
