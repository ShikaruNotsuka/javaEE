# Simulador de Nodos Periféricos y Sistemas Externos (`carga-mocks`)

Servicio liviano en Python (sin dependencias externas) que emula los nodos periféricos (`SCALE` y `TRACKING`) y el servicio SOAP de la PDI/DNIC para `carga.uy`.

Para la arquitectura detallada, flujos de comunicación y contratos completos, consultá [`docs/MOCKS.md`](../docs/MOCKS.md) y [`docs/api/nodos-perifericos.md`](../docs/api/nodos-perifericos.md).

## Módulos

- [`server.py`](server.py): Servidor HTTP principal en el puerto `8081`, dashboard general (`/`) y healthcheck (`/health`).
- [`balanza.py`](balanza.py): Emulador de balanzas en ruta (`GET /balanzas/pesajes`) y panel interactivo `/balanza`.
- [`tracking.py`](tracking.py): Simulador de posiciones GPS en segundo plano que publica al endpoint autenticado de tracking (`POST /carga-uy/api/nodos/tracking/posiciones`) y panel `/tracking`.
- [`pdi.py`](pdi.py): Servicio SOAP 1.1 de consulta patronímica por cédula (`POST /pdi/dnic`) y panel `/pdi`.
- [`ui.py`](ui.py): Layout HTML y estilos compartidos por las vistas web.

## Cómo ejecutarlo

### 1. Con Docker Compose (recomendado)

Se levanta automáticamente junto con el resto del proyecto, o podés reconstruirlo de forma individual:

```bash
docker compose up -d --build carga-mocks
```

Dentro de la red de Docker (`carga-net`), el componente central (`carga-app`) se comunica con `http://carga-mocks:8081`, mientras que desde tu navegador podés abrir:

- **Dashboard General:** http://localhost:8081/
- **Panel de Balanzas (`SCALE`):** http://localhost:8081/balanza
- **Panel de Tracking (`TRACKING`):** http://localhost:8081/tracking
- **Panel de PDI / DNIC (`SOAP`):** http://localhost:8081/pdi

### 2. Localmente con Python (sin Docker)

```bash
cd mocks
python server.py
```

Si corrés `server.py` fuera de Docker y querés que el simulador de tracking apunte a tu WildFly local en `localhost:8080`:

```powershell
$env:CENTRAL_TRACKING_URL="http://localhost:8080/carga-uy/api/nodos/tracking/posiciones"
$env:TRACKING_NODE_CREDENTIAL="101.AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8"
$env:SCALE_CLIENT_KEY="<clave-compartida-del-central>"
python mocks/server.py
```

En Docker Compose, configura `TRACKING_NODE_CREDENTIALS` (una credencial por camión) o `TRACKING_NODE_CREDENTIAL` (una para todos), y `SCALE_CLIENT_KEY`, en `.env`. Las credenciales de tracking de ejemplo se crean en `scripts/dev/seed-nodes.sql` y son solo para desarrollo. El servidor mock nunca muestra esos secretos en `/health` ni en `/tracking/status`.

## Variables de Entorno

| Variable | Default | Descripción |
|---|---|---|
| `MOCKS_PORT` | `8081` | Puerto de escucha HTTP |
| `SCALE_DELAY_MS` | `0` | Latencia simulada en balanzas (ms) |
| `SCALE_ERROR_RATE` | `0` | Porcentaje de errores `503` en balanzas (`0-100`) |
| `SCALE_UNIT` | `kg` | Unidad de peso (`kg` o `tons`) |
| `SCALE_CLIENT_KEY` | *(vacío)* | Clave que la balanza exige en `Authorization: Central <clave>`. |
| `CENTRAL_TRACKING_URL` | `http://carga-app:8080/carga-uy/api/nodos/tracking/posiciones` | Endpoint autenticado del componente central donde publica el tracking |
| `TRACKING_NODE_CREDENTIAL` | *(vacío)* | Credencial `<id>.<secreto>` enviada en `Authorization: Node <id>.<secreto>`. |
| `TRACKING_NODE_CREDENTIALS` | *(vacío)* | Una credencial por camión: `MATRÍCULA=<id>.<secreto>;…`. Si una matrícula no está, usa `TRACKING_NODE_CREDENTIAL`. |
| `TRACKING_INTERVAL_SEC` | `5` | Segundos entre pulsos GPS automáticos |
| `TRACKING_VEHICLE_COUNT` | `2` | Cantidad de vehículos simulados en simultáneo |
| `TRACKING_ERROR_RATE` | `0` | Porcentaje de pérdida de señal simulada (`0-100`) |
| `TRACKING_AUTO_START` | `false` | Iniciar el worker de tracking automáticamente al arrancar |
| `PDI_DELAY_MS` | `0` | Latencia simulada en PDI SOAP (ms) |
| `PDI_ERROR_RATE` | `0` | Porcentaje de errores `soap:Fault` en PDI (`0-100`) |
