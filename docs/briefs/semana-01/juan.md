# Brief S1 — Juan — Móvil

## Contexto

Te toca la parte más exigente del móvil según la letra: **funcionar sin conexión**. La guía tiene que verse sin red una vez descargada, los eventos se guardan en el teléfono y se sincronizan al volver la conexión, **sin duplicados** (cada evento lleva un UUID generado en el dispositivo; `trip_event.id` ya es UUID en la base).

División con Nicolás C: vos sos dueño de `data/` y `sync/`; él de `ui/` y `navigation/`. Las pantallas usan tu repositorio, nunca la API directamente.

## Tareas

### M4 — Base de datos local con Room (M · 2 pts)
- **Qué:** en `carga-mobile/.../data/`:
  - entidad `ViajeLocal` (guía + vehículo + estado + `version` del servidor).
  - entidad `EventoPendiente` (`id` UUID generado con `UUID.randomUUID()`, `tripId`, tipo, `eventAt`, volumen, descripción, `syncState` = `PENDING` / `SENT`, intentos).
  - DAOs y `TripRepository` con `Flow` para que la UI se actualice sola.
- **Depende de:** M1 (Nicolás C, día 1); contrato de Dámaso (`docs/api/chofer.md`) para los nombres de los campos.
- **Terminado:** tests de instrumentación de los DAOs (insertar y leer, filtrar pendientes).

### M5 — Viaje disponible sin conexión (M · 2 pts)
- **Qué:** el repositorio es *offline-first*: la UI siempre lee de Room; al abrir la app (o al refrescar) intenta `GET /api/chofer/viaje-asignado` y, si responde, actualiza Room. Sin red, se muestra lo último guardado. `registrarEvento()` guarda en Room como `PENDING` y encola la sincronización.
- **Depende de:** B4 (Dámaso).
- **Terminado:** abrir la app con red → modo avión → cerrar y abrir → el viaje sigue visible.

### M6 — Sincronización de eventos con WorkManager (L · 3 pts)
- **Qué:** `SyncWorker` con la condición "hay red" (`NetworkType.CONNECTED`): toma los `PENDING` en orden de `eventAt`, los envía a `POST /api/chofer/eventos` (B5) y los marca `SENT`. Reintento con backoff exponencial si falla. Encolar como *unique work* para no correr dos sincronizaciones a la vez.
- **Caso clave a probar:** el servidor recibe el evento pero la respuesta se pierde → el móvil reintenta con el **mismo UUID** → el servidor no duplica (B5).
- **Terminado:** en el emulador: modo avión → registrar 2 eventos → quitar el modo avión → llegan solos, **una vez cada uno**, aunque la app esté cerrada.

## Ramas sugeridas
`feature/mobile-room` · `feature/mobile-offline-viaje` · `feature/mobile-sync`

## Fuera de alcance (semana 2)
Política de resolución de conflictos (viaje modificado desde la web mientras el chofer estaba sin conexión): **empezá a anotar casos** mientras implementás, la vas a documentar la semana que viene.
