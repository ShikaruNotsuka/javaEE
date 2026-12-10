# Brief S1 — Dámaso — Backend

## Contexto

Sos el dueño de la **API que consume la app del chofer** y del primer paso de la **integración asincrónica de tracking**. La API del chofer tiene que soportar reenvíos: el móvil manda eventos guardados sin conexión, y si el mismo evento llega dos veces **no se puede duplicar**.

## Tareas

### B4 — API chofer: viaje asignado + contrato (M · 2 pts) — ⚠️ contrato el día 1
- **Qué:**
  - **Día 1:** escribir `docs/api/chofer.md` con los endpoints, JSON de ejemplo y códigos de error. Revisarlo con Juan y Nicolás C antes de implementar.
  - `GET /api/chofer/viaje-asignado`: viaje del chofer autenticado (rol `DRIVER`) con datos de la guía, el vehículo, el estado y la `version` del viaje. 204 si no tiene viaje.
- **Depende de:** D1, B1.
- **Terminado:** el emulador recibe el viaje del chofer demo.

### B5 — API chofer: registrar eventos de forma idempotente (L · 3 pts)
- **Qué:** `POST /api/chofer/eventos` recibe uno o varios eventos `{ id (UUID generado en el móvil), tripId, type, eventAt, volume?, description? }`.
  - Si el `id` ya existe → no insertar y responder éxito igual (**idempotencia**).
  - Validar que el viaje sea del chofer autenticado y la transición (`TRIP_START` solo si está `ASSIGNED`, etc.). Actualizar `trip.status`.
- **Terminado:** test automático que envía el mismo evento dos veces y verifica **una sola fila** en `trip_event` (la letra pide probar la idempotencia de la sincronización).

### B6 — Spike de mensajería para tracking (M · 2 pts)
- **Qué:** cola Jakarta Messaging en WildFly (`standalone-full` o el subsistema de mensajería) + un MDB que consume un evento de tracking de prueba y lo loguea. Un endpoint o cliente simple que publica mensajes.
- **Entregable extra:** media página en `docs/` comparando Jakarta Messaging, Kafka y RabbitMQ para el volumen de tracking (la letra pide justificar la elección).
- **Terminado:** demo de publicar → ver procesado en el log de WildFly.

## Archivos que vas a tocar
`docs/api/chofer.md`, `carga-common`, `carga-ejb/.../ejb/`, `carga-web/.../web/`, `wildfly/` (configuración de la cola)

## Ramas sugeridas
`feature/api-chofer` · `feature/api-chofer-eventos` · `spike/mensajeria-tracking`

## Fuera de alcance
Subida de fotos (semana 2), resolución de conflictos (semana 2), nodo periférico de tracking real (semana 3).
