"""
Servidor Principal de Mocks y Simulador de Nodos Periféricos (carga-mocks).
Delega en módulos especializados:
  - balanza.py  -> Nodos periféricos SCALE (GET /balanzas/pesajes y panel /balanza)
  - tracking.py -> Nodos periféricos TRACKING (Worker hacia JMS y panel /tracking)
  - pdi.py      -> Servicio SOAP DNIC (POST /pdi/dnic y panel /pdi)
"""

import html
from http.server import BaseHTTPRequestHandler, HTTPServer
import json
import os
import urllib.parse

import balanza
import pdi
import tracking
from ui import render_page

SIMULATE_OUTAGE = False


def render_dashboard() -> bytes:
    b_stat = balanza.get_status()
    t_stat = tracking.get_status()
    p_stat = pdi.get_status()

    b_down = SIMULATE_OUTAGE or b_stat["config"]["outage"]
    p_down = SIMULATE_OUTAGE or p_stat["config"]["outage"]
    t_running = t_stat["config"]["running"]

    body = f"""
    <div class="card">
      <h2>Panel Central de Simulación — <code>carga-mocks</code></h2>
      <p class="muted" style="margin:0;">
        Desde este servidor (expuesto en <code>http://localhost:8081</code> y accesible por el backend central como
        <code>http://carga-mocks:8081</code> dentro de la red Docker <code>carga-net</code>) podés configurar la
        comunicación emulada, inyectar demoras o caídas (modo degradado) y administrar los datos de prueba de cada nodo.
      </p>
    </div>

    <div class="grid">
      <div class="card">
        <div class="actions-bar" style="justify-content: space-between; margin-bottom: 0.5rem;">
          <h3 style="margin:0;">Balanzas (<code>SCALE</code>)</h3>
          {
            '<span class="badge badge-down">CAÍDA 503</span>'
            if b_down
            else '<span class="badge badge-up">OPERATIVA</span>'
          }
        </div>
        <p class="muted">
          Endpoint REST (Pull): <code>GET /balanzas/pesajes</code><br>
          Nodos configurados: <strong>{b_stat['nodesCount']}</strong> · Pesajes de prueba: <strong>{b_stat['weighingsCount']}</strong><br>
          Demora: <code>{b_stat['config']['delayMs']} ms</code> · Error: <code>{b_stat['config']['errorRate']}%</code> · Unidad: <code>{b_stat['config']['unit']}</code>
        </p>
        <div class="actions-bar">
          <a class="btn" href="/balanza">Abrir panel /balanza &rarr;</a>
          <a class="btn btn-secondary" href="/balanzas/pesajes?licensePlate=ATP%201234" target="_blank">Ver JSON</a>
        </div>
      </div>

      <div class="card">
        <div class="actions-bar" style="justify-content: space-between; margin-bottom: 0.5rem;">
          <h3 style="margin:0;">Tracking GPS (<code>TRACKING</code>)</h3>
          {
            '<span class="badge badge-up">ENVIANDO</span>'
            if t_running
            else '<span class="badge badge-warn">DETENIDO</span>'
          }
        </div>
        <p class="muted">
          Comunicación (Push &rarr; JMS): <code>POST /carga-uy/api/nodos/tracking/posiciones</code><br>
          Frecuencia: cada <strong>{t_stat['config']['intervalSec']} s</strong> · Vehículos: <strong>{t_stat['config']['vehicleCount']}</strong><br>
          Pulsos enviados: <strong>{t_stat['totalSent']}</strong> · Errores/Omitidos: <strong>{t_stat['totalErrors']}</strong>
        </p>
        <div class="actions-bar">
          <a class="btn" href="/tracking">Abrir panel /tracking &rarr;</a>
          <a class="btn btn-secondary" href="/tracking/status" target="_blank">Estado JSON</a>
        </div>
      </div>

      <div class="card">
        <div class="actions-bar" style="justify-content: space-between; margin-bottom: 0.5rem;">
          <h3 style="margin:0;">PDI / DNIC (SOAP)</h3>
          {
            '<span class="badge badge-down">SOAP FAULT 503</span>'
            if p_down
            else '<span class="badge badge-up">OPERATIVA</span>'
          }
        </div>
        <p class="muted">
          Endpoint SOAP (Pull): <code>POST /pdi/dnic</code><br>
          Personas en catálogo: <strong>{p_stat['personasCount']}</strong><br>
          Demora: <code>{p_stat['config']['delayMs']} ms</code> · Error: <code>{p_stat['config']['errorRate']}%</code>
        </p>
        <div class="actions-bar">
          <a class="btn" href="/pdi">Abrir panel /pdi &rarr;</a>
        </div>
      </div>
    </div>

    <div class="card">
      <h3>Resumen de Endpoints de API y Control</h3>
      <table>
        <thead>
          <tr>
            <th>Método</th>
            <th>Ruta</th>
            <th>Módulo</th>
            <th>Descripción</th>
          </tr>
        </thead>
        <tbody>
          <tr>
            <td><code>GET</code></td>
            <td><a href="/balanza"><code>/balanza</code></a> · <a href="/tracking"><code>/tracking</code></a> · <a href="/pdi"><code>/pdi</code></a></td>
            <td>UI Web</td>
            <td>Paneles interactivos para configurar la comunicación emulada y datos de prueba.</td>
          </tr>
          <tr>
            <td><code>GET</code></td>
            <td><a href="/balanzas/pesajes?licensePlate=ATP%201234" target="_blank"><code>/balanzas/pesajes</code></a></td>
            <td><code>balanza.py</code></td>
            <td>Consulta de pesajes por vehículo (<code>licensePlate</code> / <code>matricula</code>) y fecha (<code>date</code> / <code>fecha</code>).</td>
          </tr>
          <tr>
            <td><code>POST</code></td>
            <td><code>/pdi/dnic</code></td>
            <td><code>pdi.py</code></td>
            <td>Servicio SOAP 1.1 de consulta patronímica por cédula (<code>&lt;dnic:documento&gt;</code>).</td>
          </tr>
          <tr>
            <td><code>GET</code></td>
            <td><a href="/tracking/status" target="_blank"><code>/tracking/status</code></a></td>
            <td><code>tracking.py</code></td>
            <td>Estado del simulador de tracking GPS y bitácora de últimos envíos a WildFly.</td>
          </tr>
          <tr>
            <td><code>GET</code></td>
            <td><a href="/health" target="_blank"><code>/health</code></a></td>
            <td><code>server.py</code></td>
            <td>Healthcheck JSON con el estado detallado de los tres módulos.</td>
          </tr>
          <tr>
            <td><code>POST</code></td>
            <td><code>/control/toggle-outage</code></td>
            <td><code>server.py</code></td>
            <td>Activa o desactiva la simulación de caída global (503 Service Unavailable).</td>
          </tr>
        </tbody>
      </table>
    </div>
    """
    return render_page("Dashboard Principal", "home", body, SIMULATE_OUTAGE)


class MockHandler(BaseHTTPRequestHandler):

    def _send_json(self, status_code: int, data: dict):
        self.send_response(status_code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.end_headers()
        self.wfile.write(json.dumps(data, indent=2, ensure_ascii=False).encode("utf-8"))

    def _send_html(self, status_code: int, html_bytes: bytes):
        self.send_response(status_code)
        self.send_header("Content-Type", "text/html; charset=utf-8")
        self.end_headers()
        self.wfile.write(html_bytes)

    def _redirect(self, location: str):
        self.send_response(303)
        self.send_header("Location", location)
        self.end_headers()

    def _parse_body_params(self) -> tuple[str, dict]:
        content_length = int(self.headers.get("Content-Length", 0))
        raw_body = self.rfile.read(content_length).decode("utf-8", errors="ignore") if content_length > 0 else ""
        content_type = (self.headers.get("Content-Type") or "").lower()
        if "application/json" in content_type and raw_body.strip():
            parsed = json.loads(raw_body)
            if not isinstance(parsed, dict):
                raise ValueError("JSON body must be an object")
            return raw_body, parsed
        parsed_qs = urllib.parse.parse_qs(raw_body, keep_blank_values=True)
        flat = {k: v[0] if len(v) == 1 else v for k, v in parsed_qs.items()}
        return raw_body, flat

    def do_GET(self):
        parsed_url = urllib.parse.urlparse(self.path)
        path = parsed_url.path.rstrip("/") or "/"
        query = urllib.parse.parse_qs(parsed_url.query)

        if path == "/health":
            self._send_json(200, {
                "status": "UP",
                "service": "carga-mocks",
                "outage_simulation": SIMULATE_OUTAGE,
                "modules": {
                    "balanza": balanza.get_status(),
                    "tracking": tracking.get_status(),
                    "pdi": pdi.get_status(),
                },
            })
            return

        # Vistas HTML del panel de control (siempre accesibles aunque haya outage simulado)
        if path == "/":
            self._send_html(200, render_dashboard())
            return

        if path in ("/balanza", "/balanzas"):
            self._send_html(200, balanza.render_balanza_page(SIMULATE_OUTAGE))
            return

        if path == "/tracking":
            self._send_html(200, tracking.render_tracking_page(SIMULATE_OUTAGE))
            return

        if path == "/tracking/status":
            self._send_json(200, tracking.get_status())
            return

        if path == "/pdi":
            self._send_html(200, pdi.render_pdi_page(SIMULATE_OUTAGE))
            return

        # Endpoint de API de Balanzas consumido por el componente central
        if path.startswith("/balanzas/pesajes"):
            status_code, payload = balanza.handle_query_pesajes(
                query,
                SIMULATE_OUTAGE,
                self.headers.get("Authorization"),
            )
            self._send_json(status_code, payload)
            return

        self.send_response(404)
        self.end_headers()

    def do_POST(self):
        global SIMULATE_OUTAGE
        parsed_url = urllib.parse.urlparse(self.path)
        path = parsed_url.path.rstrip("/") or "/"

        # Endpoint SOAP de PDI / DNIC consumido por el componente central
        if path.startswith("/pdi/dnic"):
            content_length = int(self.headers.get("Content-Length", 0))
            raw_body = self.rfile.read(content_length).decode("utf-8", errors="ignore") if content_length > 0 else ""
            status_code, xml_response = pdi.handle_soap_dnic(raw_body, SIMULATE_OUTAGE)
            self.send_response(status_code)
            self.send_header("Content-Type", "text/xml; charset=utf-8")
            self.end_headers()
            self.wfile.write(xml_response.encode("utf-8"))
            return

        try:
            raw_body, params = self._parse_body_params()
        except (ValueError, json.JSONDecodeError) as exc:
            self._send_json(400, {"error": f"Invalid request body: {exc}"})
            return

        try:
            # Control global de caída (compatible con curl/API y con formulario HTML)
            if path == "/control/toggle-outage":
                SIMULATE_OUTAGE = not SIMULATE_OUTAGE
                if "redirect" in params:
                    self._redirect(str(params["redirect"]))
                    return
                self._send_json(200, {"outage_simulation": SIMULATE_OUTAGE})
                return

            # Acciones del panel /balanza
            if path == "/balanza/config":
                balanza.update_config(params)
                if "application/json" in (self.headers.get("Content-Type") or "").lower():
                    self._send_json(200, balanza.get_status())
                else:
                    self._redirect("/balanza")
                return

            if path == "/balanza/weighings":
                balanza.add_weighing(params)
                if "application/json" in (self.headers.get("Content-Type") or "").lower():
                    self._send_json(200, balanza.get_status())
                else:
                    self._redirect("/balanza")
                return

            # Acciones del panel /tracking
            if path == "/tracking/config":
                tracking.update_config(params)
                if "application/json" in (self.headers.get("Content-Type") or "").lower():
                    self._send_json(200, tracking.get_status())
                else:
                    self._redirect("/tracking")
                return

            if path == "/tracking/send-once":
                result = tracking.send_manual_pulse(params)
                if "application/json" in (self.headers.get("Content-Type") or "").lower():
                    self._send_json(200, result)
                else:
                    self._redirect("/tracking")
                return

            # Acciones del panel /pdi
            if path == "/pdi/config":
                pdi.update_config(params)
                if "application/json" in (self.headers.get("Content-Type") or "").lower():
                    self._send_json(200, pdi.get_status())
                else:
                    self._redirect("/pdi")
                return

            if path == "/pdi/personas":
                pdi.upsert_persona(params)
                if "application/json" in (self.headers.get("Content-Type") or "").lower():
                    self._send_json(200, pdi.get_status())
                else:
                    self._redirect("/pdi")
                return

            if path == "/pdi/test-soap":
                doc = str(params.get("documento") or "12345678")
                soap_req = f"<dnic:obtenerPersona><dnic:documento>{html.escape(doc)}</dnic:documento></dnic:obtenerPersona>"
                pdi.handle_soap_dnic(soap_req, SIMULATE_OUTAGE)
                self._redirect("/pdi")
                return
        except (ValueError, TypeError) as exc:
            self._send_json(400, {"error": f"Invalid parameter value: {exc}"})
            return

        self.send_response(404)
        self.end_headers()


def run(port: int = None):
    if port is None:
        port = int(os.environ.get("MOCKS_PORT", "8081"))
    tracking.ensure_worker_started()
    server_address = ("0.0.0.0", port)
    httpd = HTTPServer(server_address, MockHandler)
    print(f"carga-mocks corriendo en http://0.0.0.0:{port} (Paneles: /, /balanza, /tracking, /pdi)...")
    httpd.serve_forever()


if __name__ == "__main__":
    run()
