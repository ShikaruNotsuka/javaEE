"""
Módulo de Emulación de Sistema Externo PDI / DNIC (SOAP 1.1).
- Endpoint SOAP consumido por el componente central: POST /pdi/dnic
- Panel de configuración y catálogo de cédulas de prueba: GET /pdi
"""

import html
import os
import random
import re
import time
from ui import render_page

CONFIG = {
    "outage": False,
    "delayMs": int(os.environ.get("PDI_DELAY_MS", "0")),
    "errorRate": int(os.environ.get("PDI_ERROR_RATE", "0")),
}


def _default_personas():
    return {
        "12345678": {
            "documento": "12345678",
            "primerNombre": "Carlos",
            "primerApellido": "Rodríguez",
            "fechaNacimiento": "1985-04-12",
            "nacionalidad": "Uruguaya",
            "vigente": True,
            "rolReferencia": "Responsable Demo (responsable@demo.carga.uy)",
        },
        "87654321": {
            "documento": "87654321",
            "primerNombre": "Juan",
            "primerApellido": "Pérez",
            "fechaNacimiento": "1990-05-14",
            "nacionalidad": "Uruguaya",
            "vigente": True,
            "rolReferencia": "Chofer Demo (chofer@demo.carga.uy)",
        },
        "45678901": {
            "documento": "45678901",
            "primerNombre": "Lucía",
            "primerApellido": "Fernández",
            "fechaNacimiento": "1988-11-23",
            "nacionalidad": "Uruguaya",
            "vigente": True,
            "rolReferencia": "Funcionario / Administrativo de prueba",
        },
        "11223344": {
            "documento": "11223344",
            "primerNombre": "Martín",
            "primerApellido": "Sosa",
            "fechaNacimiento": "1979-02-03",
            "nacionalidad": "Uruguaya",
            "vigente": False,
            "rolReferencia": "Documento NO vigente (caso de prueba negativo)",
        },
    }


PERSONAS = _default_personas()
_LAST_SOAP_RESULT = None


def get_status():
    return {
        "module": "pdi",
        "protocol": "SOAP 1.1",
        "config": dict(CONFIG),
        "personasCount": len(PERSONAS),
    }


def _extract_documento(xml_body: str) -> str:
    if not xml_body:
        return "12345678"
    match = re.search(r"<(?:\w+:)?(?:documento|nationalId)>\s*([^<\s]+)\s*</", xml_body, re.IGNORECASE)
    if match:
        return match.group(1).strip()
    return "12345678"


def build_soap_response(persona: dict) -> str:
    vigente_str = "true" if persona.get("vigente", True) else "false"
    return f"""<?xml version="1.0" encoding="UTF-8"?>
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:dnic="http://dnic.gub.uy/ws/">
   <soapenv:Header/>
   <soapenv:Body>
      <dnic:obtenerPersonaResponse>
         <dnic:persona>
            <dnic:documento>{html.escape(str(persona['documento']))}</dnic:documento>
            <dnic:primerNombre>{html.escape(str(persona['primerNombre']))}</dnic:primerNombre>
            <dnic:primerApellido>{html.escape(str(persona['primerApellido']))}</dnic:primerApellido>
            <dnic:fechaNacimiento>{html.escape(str(persona['fechaNacimiento']))}</dnic:fechaNacimiento>
            <dnic:nacionalidad>{html.escape(str(persona['nacionalidad']))}</dnic:nacionalidad>
            <dnic:vigente>{vigente_str}</dnic:vigente>
         </dnic:persona>
      </dnic:obtenerPersonaResponse>
   </soapenv:Body>
</soapenv:Envelope>"""


def build_soap_fault(reason: str) -> str:
    return f"""<?xml version="1.0" encoding="UTF-8"?>
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/">
   <soapenv:Body>
      <soapenv:Fault>
         <faultcode>soapenv:Server</faultcode>
         <faultstring>{html.escape(reason)}</faultstring>
      </soapenv:Fault>
   </soapenv:Body>
</soapenv:Envelope>"""


def handle_soap_dnic(request_body: str, global_outage: bool):
    """Procesa POST /pdi/dnic y devuelve (status_code, xml_string)."""
    global _LAST_SOAP_RESULT

    if CONFIG["delayMs"] > 0:
        time.sleep(CONFIG["delayMs"] / 1000.0)

    if global_outage or CONFIG["outage"]:
        xml_fault = build_soap_fault("Service Unavailable (Simulated PDI Outage)")
        _LAST_SOAP_RESULT = (503, xml_fault)
        return 503, xml_fault

    if CONFIG["errorRate"] > 0 and random.randint(1, 100) <= CONFIG["errorRate"]:
        xml_fault = build_soap_fault(f"Service Unavailable (Random {CONFIG['errorRate']}% PDI Error)")
        _LAST_SOAP_RESULT = (503, xml_fault)
        return 503, xml_fault

    doc = _extract_documento(request_body)
    persona = PERSONAS.get(doc)
    if not persona:
        persona = {
            "documento": doc,
            "primerNombre": "Ciudadano",
            "primerApellido": f"Doc-{doc}",
            "fechaNacimiento": "1990-01-01",
            "nacionalidad": "Uruguaya",
            "vigente": True,
        }

    xml_ok = build_soap_response(persona)
    _LAST_SOAP_RESULT = (200, xml_ok)
    return 200, xml_ok


def update_config(params: dict):
    delay_ms = CONFIG["delayMs"]
    error_rate = CONFIG["errorRate"]

    if "delayMs" in params and str(params["delayMs"]).strip() != "":
        delay_ms = max(0, min(30000, int(params["delayMs"])))
    if "errorRate" in params and str(params["errorRate"]).strip() != "":
        error_rate = max(0, min(100, int(params["errorRate"])))

    if "outage" in params:
        val = str(params["outage"]).lower()
        CONFIG["outage"] = val in ("true", "1", "on", "yes")
    else:
        CONFIG["outage"] = False

    CONFIG["delayMs"] = delay_ms
    CONFIG["errorRate"] = error_rate


def upsert_persona(params: dict):
    global PERSONAS
    action = params.get("action", "")
    if action == "reset":
        PERSONAS = _default_personas()
        return

    doc = (params.get("documento") or "").strip()
    if not doc:
        return
    vigente_val = str(params.get("vigente", "true")).lower() in ("true", "1", "on", "yes")
    PERSONAS[doc] = {
        "documento": doc,
        "primerNombre": (params.get("primerNombre") or "Nombre").strip(),
        "primerApellido": (params.get("primerApellido") or "Apellido").strip(),
        "fechaNacimiento": (params.get("fechaNacimiento") or "1990-05-14").strip(),
        "nacionalidad": (params.get("nacionalidad") or "Uruguaya").strip(),
        "vigente": vigente_val,
        "rolReferencia": (params.get("rolReferencia") or "Agregado desde panel /pdi").strip(),
    }


def render_pdi_page(global_outage: bool) -> bytes:
    is_down = global_outage or CONFIG["outage"]
    status_badge = (
        '<span class="badge badge-down">CAÍDA SIMULADA (SOAP FAULT 503)</span>'
        if is_down
        else '<span class="badge badge-up">OPERATIVA (SOAP 200 OK)</span>'
    )

    rows = []
    for doc, p in PERSONAS.items():
        vig_badge = (
            '<span class="badge badge-up">Vigente</span>'
            if p.get("vigente", True)
            else '<span class="badge badge-down">No vigente</span>'
        )
        rows.append(f"""
        <tr>
          <td><code>{html.escape(doc)}</code></td>
          <td><strong>{html.escape(p['primerNombre'])} {html.escape(p['primerApellido'])}</strong></td>
          <td>{html.escape(p['fechaNacimiento'])}</td>
          <td>{html.escape(p['nacionalidad'])}</td>
          <td>{vig_badge}</td>
          <td class="muted">{html.escape(p.get('rolReferencia', ''))}</td>
        </tr>
        """)

    sample_request = """<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:dnic="http://dnic.gub.uy/ws/">
   <soapenv:Header/>
   <soapenv:Body>
      <dnic:obtenerPersona>
         <dnic:documento>12345678</dnic:documento>
      </dnic:obtenerPersona>
   </soapenv:Body>
</soapenv:Envelope>"""

    sample_status, sample_response = (
        _LAST_SOAP_RESULT
        if _LAST_SOAP_RESULT is not None
        else (200, build_soap_response(PERSONAS["12345678"]))
    )

    body = f"""
    <div class="card">
      <div class="actions-bar" style="justify-content: space-between;">
        <div>
          <h2>Módulo PDI / DNIC — Servicio Básico de Información (SOAP 1.1)</h2>
          <p class="muted" style="margin:0;">
            Comunicación <strong>PULL (SOAP XML)</strong>: El Componente Central invoca <code>POST /pdi/dnic</code> enviando el tag <code>&lt;dnic:documento&gt;</code>.
          </p>
        </div>
        {status_badge}
      </div>
    </div>

    <div class="grid">
      <div class="card">
        <h3>1. Configurar Resiliencia SOAP</h3>
        <p class="muted">Simulá demoras o fallos <code>soap:Fault</code> para validar el manejo de errores del cliente SOAP.</p>
        <form method="POST" action="/pdi/config">
          <div class="form-row">
            <div>
              <label for="delayMs">Demora artificial (ms)</label>
              <input type="number" id="delayMs" name="delayMs" min="0" max="30000" value="{CONFIG['delayMs']}">
            </div>
            <div>
              <label for="errorRate">Tasa de error aleatorio (%)</label>
              <input type="number" id="errorRate" name="errorRate" min="0" max="100" value="{CONFIG['errorRate']}">
            </div>
          </div>
          <div style="margin-bottom: 1rem;">
            <label style="display:flex; align-items:center; gap:0.5rem; cursor:pointer;">
              <input type="checkbox" name="outage" value="true" {"checked" if CONFIG["outage"] else ""}>
              <span>Forzar caída de PDI/DNIC (responder <code>503</code> con <code>&lt;soapenv:Fault&gt;</code>)</span>
            </label>
          </div>
          <button type="submit" class="btn">Guardar configuración</button>
        </form>

        <hr style="border:none; border-top:1px solid var(--border); margin: 1.1rem 0;">
        <h3>Probar Consulta SOAP desde el Panel</h3>
        <form method="POST" action="/pdi/test-soap">
          <div class="form-row">
            <div>
              <label for="testDoc">Documento a consultar (<code>&lt;dnic:documento&gt;</code>)</label>
              <input type="text" id="testDoc" name="documento" value="12345678" required>
            </div>
          </div>
          <button type="submit" class="btn btn-secondary">Ejecutar prueba SOAP</button>
        </form>
      </div>

      <div class="card">
        <h3>2. Agregar / Editar Persona en el Catálogo DNIC</h3>
        <p class="muted">Registrá nuevas cédulas para probar altas de choferes, funcionarios o responsables.</p>
        <form method="POST" action="/pdi/personas">
          <div class="form-row">
            <div>
              <label for="documento">Cédula / Documento</label>
              <input type="text" id="documento" name="documento" placeholder="Ej: 51234567" required>
            </div>
            <div>
              <label for="fechaNacimiento">Fecha de Nacimiento</label>
              <input type="date" id="fechaNacimiento" name="fechaNacimiento" value="1992-08-20" required>
            </div>
          </div>
          <div class="form-row">
            <div>
              <label for="primerNombre">Primer Nombre</label>
              <input type="text" id="primerNombre" name="primerNombre" placeholder="Ej: Mateo" required>
            </div>
            <div>
              <label for="primerApellido">Primer Apellido</label>
              <input type="text" id="primerApellido" name="primerApellido" placeholder="Ej: Silva" required>
            </div>
          </div>
          <div class="form-row">
            <div>
              <label for="nacionalidad">Nacionalidad</label>
              <input type="text" id="nacionalidad" name="nacionalidad" value="Uruguaya" required>
            </div>
            <div>
              <label for="vigente">Estado del Documento</label>
              <select id="vigente" name="vigente">
                <option value="true" selected>Vigente (true)</option>
                <option value="false">No vigente (false)</option>
              </select>
            </div>
          </div>
          <div style="margin-bottom: 0.85rem;">
            <label for="rolReferencia">Nota / Rol de referencia</label>
            <input type="text" id="rolReferencia" name="rolReferencia" placeholder="Ej: Chofer de prueba empresa 2">
          </div>
          <div class="actions-bar">
            <button type="submit" class="btn btn-success">Guardar persona</button>
          </div>
        </form>
        <form method="POST" action="/pdi/personas" style="margin-top: 0.6rem;">
          <input type="hidden" name="action" value="reset">
          <button type="submit" class="btn btn-secondary">Restaurar catálogo por defecto</button>
        </form>
      </div>
    </div>

    <div class="card">
      <h3>3. Catálogo de Personas de Prueba ({len(PERSONAS)})</h3>
      <table>
        <thead>
          <tr>
            <th>Documento</th>
            <th>Nombre Completo</th>
            <th>Fecha Nac.</th>
            <th>Nacionalidad</th>
            <th>Estado</th>
            <th>Referencia</th>
          </tr>
        </thead>
        <tbody>
          {"".join(rows)}
        </tbody>
      </table>
    </div>

    <div class="grid">
      <div class="card">
        <h3>4. Ejemplo de Petición SOAP (<code>POST /pdi/dnic</code>)</h3>
        <pre><code>{html.escape(sample_request)}</code></pre>
      </div>
      <div class="card">
        <h3>5. Última Respuesta XML Generada (HTTP {sample_status})</h3>
        <pre><code>{html.escape(sample_response)}</code></pre>
      </div>
    </div>
    """
    return render_page("PDI / DNIC (SOAP)", "pdi", body, global_outage)
