"""
Módulo de Emulación de Nodos Periféricos de Balanza (SCALE).
- Endpoint REST consumido por el componente central: GET /balanzas/pesajes
- Panel de configuración y datos de prueba: GET /balanza
"""

from datetime import date
import hmac
import html
import json
import os
import random
import time
from ui import render_page

SCALE_NODES = [
    {"id": 1, "name": "Peaje Pando (Ruta Interbalnearia km 32)", "nodeType": "SCALE", "active": True},
    {"id": 2, "name": "Peaje Solís (Ruta Interbalnearia km 81)", "nodeType": "SCALE", "active": True},
    {"id": 3, "name": "Balanza Paso de los Toros (Ruta 5 km 248)", "nodeType": "SCALE", "active": True},
]

CONFIG = {
    "outage": False,
    "delayMs": int(os.environ.get("SCALE_DELAY_MS", "0")),
    "errorRate": int(os.environ.get("SCALE_ERROR_RATE", "0")),
    "unit": os.environ.get("SCALE_UNIT", "kg"),
}
_SCALE_CLIENT_KEY = os.environ.get("SCALE_CLIENT_KEY", "").strip()


def _default_weighings():
    today = date.today().isoformat()
    return [
        {
            "id": 1,
            "licensePlate": "ATP 1234",
            "date": today,
            "peripheralNodeId": 1,
            "nodeType": "SCALE",
            "tollName": "Peaje Pando (Ruta Interbalnearia km 32)",
            "time": "10:15:30Z",
            "recordedWeightKg": 24500,
            "axleWeightsKg": [6000, 9500, 9000],
        },
        {
            "id": 2,
            "licensePlate": "ATP 1234",
            "date": today,
            "peripheralNodeId": 2,
            "nodeType": "SCALE",
            "tollName": "Peaje Solís (Ruta Interbalnearia km 81)",
            "time": "12:45:10Z",
            "recordedWeightKg": 24450,
            "axleWeightsKg": [5950, 9500, 9000],
        },
        {
            "id": 3,
            "licensePlate": "ABC1234",
            "date": today,
            "peripheralNodeId": 3,
            "nodeType": "SCALE",
            "tollName": "Balanza Paso de los Toros (Ruta 5 km 248)",
            "time": "09:30:00Z",
            "recordedWeightKg": 32800,
            "axleWeightsKg": [7200, 12800, 12800],
        },
    ]


WEIGHINGS = _default_weighings()


def get_status():
    safe_config = dict(CONFIG)
    safe_config["hasClientKey"] = bool(_SCALE_CLIENT_KEY)
    return {
        "module": "balanza",
        "nodeType": "SCALE",
        "config": safe_config,
        "nodesCount": len(SCALE_NODES),
        "weighingsCount": len(WEIGHINGS),
    }


def _convert_weight(weight_kg: float, unit: str):
    if unit == "tons":
        return round(weight_kg / 1000.0, 3)
    return weight_kg


def handle_query_pesajes(query: dict, global_outage: bool, authorization: str | None = None):
    """
    Responde a GET /balanzas/pesajes?licensePlate=...&date=...&unit=...
    Soporta también los parámetros legados ?matricula=...&fecha=...
    """
    expected = f"Central {_SCALE_CLIENT_KEY}" if _SCALE_CLIENT_KEY else ""
    if not expected or authorization is None or not hmac.compare_digest(authorization, expected):
        return 401, {
            "error": "UNAUTHORIZED",
            "message": "Credencial del componente central inválida.",
            "nodeType": "SCALE",
        }

    if CONFIG["delayMs"] > 0:
        time.sleep(CONFIG["delayMs"] / 1000.0)

    if global_outage or CONFIG["outage"]:
        return 503, {
            "error": "Service Unavailable (Simulated Scale Outage)",
            "nodeType": "SCALE",
        }

    if CONFIG["errorRate"] > 0 and random.randint(1, 100) <= CONFIG["errorRate"]:
        return 503, {
            "error": f"Service Unavailable (Random {CONFIG['errorRate']}% Error Simulation)",
            "nodeType": "SCALE",
        }

# Obtener parámetros de consulta de forma opcional
    plate = (
        query.get("licensePlate", [None])[0]
        or query.get("matricula", [None])[0]
    )
    if plate is not None:
        plate = plate.strip()

    target_date = (
        query.get("date", [None])[0]
        or query.get("fecha", [None])[0]
        or date.today().isoformat()
    ).strip()
    
    try:
        date.fromisoformat(target_date)
    except ValueError:
        return 400, {
            "error": "Invalid date format. Expected YYYY-MM-DD.",
            "date": target_date,
        }

    raw_unit = query.get("unit", [None])[0]
    if raw_unit is not None and str(raw_unit).strip() != "":
        unit = str(raw_unit).strip().lower()
        if unit not in ("kg", "tons"):
            return 400, {
                "error": "Invalid unit parameter. Expected 'kg' or 'tons'.",
                "unit": raw_unit,
            }
    else:
        unit = CONFIG["unit"]

    # FILTRADO: Si viene matrícula se filtra por ella; si no viene, se devuelven todos los pesajes del día
    if plate:
        matched = [
            w for w in WEIGHINGS
            if w["licensePlate"].replace(" ", "").upper() == plate.replace(" ", "").upper()
            and w.get("date", target_date) == target_date
        ]
    else:
        # Sin matrícula: devuelve todos los pesajes registrados para la fecha solicitada
        matched = [
            w for w in WEIGHINGS
            if w.get("date", target_date) == target_date
        ]

    # Si no hay registros coincidentes, generamos los datos base para la fecha/matrícula solicitada
    if not matched:
        base_plate = plate if plate else "ATP 1234"
        matched = [
            {
                "peripheralNodeId": 1,
                "licensePlate": base_plate,
                "date": target_date,
                "nodeType": "SCALE",
                "tollName": "Peaje Pando (Ruta Interbalnearia km 32)",
                "time": "10:15:30Z",
                "recordedWeightKg": 24500,
                "axleWeightsKg": [6000, 9500, 9000],
            },
            {
                "peripheralNodeId": 2,
                "licensePlate": base_plate,
                "date": target_date,
                "nodeType": "SCALE",
                "tollName": "Peaje Solís (Ruta Interbalnearia km 81)",
                "time": "12:45:10Z",
                "recordedWeightKg": 24450,
                "axleWeightsKg": [5950, 9500, 9000],
            },
        ]

    weighings_en = []
    pesajes_legacy = []
    for item in matched:
        rec_date = item.get("date", target_date)
        recorded_at = f"{rec_date}T{item['time']}"
        weight_kg = item["recordedWeightKg"]
        axles_kg = item["axleWeightsKg"]
        weighings_en.append({
            "licensePlate": item["licensePlate"],
            "peripheralNodeId": item["peripheralNodeId"],
            "nodeType": "SCALE",
            "tollName": item["tollName"],
            "recordedAt": recorded_at,
            "recordedWeight": _convert_weight(weight_kg, unit),
            "axleWeightsKg": axles_kg,
        })
        pesajes_legacy.append({
            "peaje": item["tollName"],
            "fecha_hora": recorded_at,
            "peso_medido_kg": weight_kg,
            "peso_ejes_kg": axles_kg,
        })

    return 200, {
        "licensePlate": plate if plate else "ALL",
        "date": target_date,
        "unit": unit,
        "weighings": weighings_en,
        "matricula": plate if plate else "ALL",
        "fecha": target_date,
        "pesajes": pesajes_legacy,
    }


def update_config(params: dict):
    delay_ms = CONFIG["delayMs"]
    error_rate = CONFIG["errorRate"]
    unit = CONFIG["unit"]

    if "delayMs" in params and str(params["delayMs"]).strip() != "":
        delay_ms = max(0, min(30000, int(params["delayMs"])))
    if "errorRate" in params and str(params["errorRate"]).strip() != "":
        error_rate = max(0, min(100, int(params["errorRate"])))
    if "unit" in params and str(params["unit"]).strip() != "":
        candidate_unit = str(params["unit"]).strip().lower()
        if candidate_unit not in ("kg", "tons"):
            raise ValueError("Invalid unit: must be 'kg' or 'tons'")
        unit = candidate_unit

    if "outage" in params:
        val = str(params["outage"]).lower()
        CONFIG["outage"] = val in ("true", "1", "on", "yes")
    else:
        CONFIG["outage"] = False

    CONFIG["delayMs"] = delay_ms
    CONFIG["errorRate"] = error_rate
    CONFIG["unit"] = unit


def add_weighing(params: dict):
    global WEIGHINGS
    if params.get("action") == "reset":
        WEIGHINGS = _default_weighings()
        return

    node_id = int(params.get("peripheralNodeId") or 1)
    node = next((n for n in SCALE_NODES if n["id"] == node_id), SCALE_NODES[0])
    plate = (params.get("licensePlate") or "ATP 1234").strip().upper()
    rec_date = (params.get("date") or date.today().isoformat()).strip()
    date.fromisoformat(rec_date)
    weight_kg = int(float(params.get("recordedWeightKg") or 25000))
    axles_raw = (params.get("axleWeightsKg") or "6000,9500,9500").strip()
    try:
        axles = [int(x.strip()) for x in axles_raw.split(",") if x.strip()]
    except ValueError:
        axles = [weight_kg]

    WEIGHINGS.insert(0, {
        "id": len(WEIGHINGS) + 1,
        "licensePlate": plate,
        "date": rec_date,
        "peripheralNodeId": node["id"],
        "nodeType": "SCALE",
        "tollName": node["name"],
        "time": time.strftime("%H:%M:%SZ", time.gmtime()),
        "recordedWeightKg": weight_kg,
        "axleWeightsKg": axles,
    })


def render_balanza_page(global_outage: bool) -> bytes:
    is_down = global_outage or CONFIG["outage"]
    status_badge = (
        '<span class="badge badge-down">CAÍDA SIMULADA (503)</span>'
        if is_down
        else '<span class="badge badge-up">OPERATIVA (200 OK)</span>'
    )

    rows = []
    for w in WEIGHINGS:
        rows.append(f"""
        <tr>
          <td><code>#{w['peripheralNodeId']}</code> {html.escape(w['tollName'])}</td>
          <td><strong>{html.escape(w['licensePlate'])}</strong></td>
          <td>{html.escape(w['date'])} {html.escape(w['time'])}</td>
          <td><strong>{w['recordedWeightKg']:,} kg</strong> ({round(w['recordedWeightKg']/1000, 2)} t)</td>
          <td><code>{html.escape(json.dumps(w['axleWeightsKg']))}</code></td>
        </tr>
        """)

    node_options = "".join(
        f'<option value="{n["id"]}">Nodo #{n["id"]} — {html.escape(n["name"])}</option>'
        for n in SCALE_NODES
    )

    _, sample_payload = handle_query_pesajes(
        {"licensePlate": ["ATP 1234"]},
        False,
        f"Central {_SCALE_CLIENT_KEY}" if _SCALE_CLIENT_KEY else None,
    )

    body = f"""
    <div class="card">
      <div class="actions-bar" style="justify-content: space-between;">
        <div>
          <h2>Módulo de Balanzas en Ruta (<code>peripheral_node: SCALE</code>)</h2>
          <p class="muted" style="margin:0;">
            Comunicación <strong>PULL</strong>: El Componente Central consulta <code>GET /balanzas/pesajes?licensePlate=ATP+1234&amp;date={date.today().isoformat()}</code>.
          </p>
        </div>
        {status_badge}
      </div>
    </div>

    <div class="grid">
      <div class="card">
        <h3>1. Configurar Comunicación y Modo Degradado</h3>
        <p class="muted">Ajustá latencia, porcentaje de fallos o caída total para verificar el modo degradado del EJB central.</p>
        <form method="POST" action="/balanza/config">
          <div class="form-row">
            <div>
              <label for="delayMs">Demora artificial (ms)</label>
              <input type="number" id="delayMs" name="delayMs" min="0" max="30000" value="{CONFIG['delayMs']}">
            </div>
            <div>
              <label for="errorRate">Tasa de error aleatorio (%)</label>
              <input type="number" id="errorRate" name="errorRate" min="0" max="100" value="{CONFIG['errorRate']}">
            </div>
            <div>
              <label for="unit">Unidad de peso (JSON)</label>
              <select id="unit" name="unit">
                <option value="kg" {"selected" if CONFIG["unit"] == "kg" else ""}>Kilogramos (kg)</option>
                <option value="tons" {"selected" if CONFIG["unit"] == "tons" else ""}>Toneladas (tons)</option>
              </select>
            </div>
          </div>
          <div style="margin-bottom: 1rem;">
            <label style="display:flex; align-items:center; gap:0.5rem; cursor:pointer;">
              <input type="checkbox" name="outage" value="true" {"checked" if CONFIG["outage"] else ""}>
              <span>Forzar caída de Balanzas (responder <code>503 Service Unavailable</code>)</span>
            </label>
          </div>
          <div class="actions-bar">
            <button type="submit" class="btn">Guardar configuración</button>
            <a class="btn btn-secondary" href="/balanzas/pesajes?licensePlate=ATP%201234&date={date.today().isoformat()}" target="_blank">
              Probar GET /balanzas/pesajes (JSON)
            </a>
          </div>
        </form>
      </div>

      <div class="card">
        <h3>2. Agregar Pesaje de Prueba</h3>
        <p class="muted">Cargá un pesaje para cualquier matrícula (ej. sobrepeso para disparar fiscalización).</p>
        <form method="POST" action="/balanza/weighings">
          <div class="form-row">
            <div>
              <label for="licensePlate">Matrícula (<code>licensePlate</code>)</label>
              <input type="text" id="licensePlate" name="licensePlate" value="ATP 1234" required>
            </div>
            <div>
              <label for="date">Fecha (<code>date</code>)</label>
              <input type="date" id="date" name="date" value="{date.today().isoformat()}" required>
            </div>
          </div>
          <div class="form-row">
            <div>
              <label for="peripheralNodeId">Nodo Periférico (<code>SCALE</code>)</label>
              <select id="peripheralNodeId" name="peripheralNodeId">
                {node_options}
              </select>
            </div>
            <div>
              <label for="recordedWeightKg">Peso total registrado (kg)</label>
              <input type="number" id="recordedWeightKg" name="recordedWeightKg" value="28500" min="100" required>
            </div>
          </div>
          <div style="margin-bottom: 0.85rem;">
            <label for="axleWeightsKg">Pesos por eje en kg (separados por coma)</label>
            <input type="text" id="axleWeightsKg" name="axleWeightsKg" value="6500,11000,11000">
          </div>
          <div class="actions-bar">
            <button type="submit" class="btn btn-success">Agregar pesaje</button>
          </div>
        </form>
        <form method="POST" action="/balanza/weighings" style="margin-top: 0.6rem;">
          <input type="hidden" name="action" value="reset">
          <button type="submit" class="btn btn-secondary">Restaurar datos de prueba iniciales</button>
        </form>
      </div>
    </div>

    <div class="card">
      <h3>3. Pesajes Cargados en Memoria ({len(WEIGHINGS)})</h3>
      <table>
        <thead>
          <tr>
            <th>Nodo Periférico</th>
            <th>Matrícula</th>
            <th>Fecha / Hora (UTC)</th>
            <th>Peso Registrado</th>
            <th>Ejes (kg)</th>
          </tr>
        </thead>
        <tbody>
          {"".join(rows)}
        </tbody>
      </table>
    </div>

    <div class="card">
      <h3>4. Ejemplo de Respuesta JSON (<code>GET /balanzas/pesajes?licensePlate=ATP%201234</code>)</h3>
      <pre><code>{html.escape(json.dumps(sample_payload, indent=2, ensure_ascii=False))}</code></pre>
    </div>
    """
    return render_page("Balanzas (SCALE)", "balanza", body, global_outage)
