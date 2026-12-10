```markdown
# Especificación de API: Módulo Chofer (`carga.uy`)

> Contrato de B4 y B5 · Responsable: Dámaso Tor

Este documento define los endpoints REST que consume la aplicación móvil de choferes (`carga-mobile`) en `carga.uy`. Todos los endpoints requieren autenticación mediante token JWT (`Authorization: Bearer <token>`) con el rol **`DRIVER`** (ver [`docs/auth.md`](../auth.md)).

El registro de eventos en ruta soporta funcionamiento offline y reintentos automáticos mediante **idempotencia por UUID** generado en el dispositivo móvil y validación de transiciones de estado.

---

## 1. Obtener viaje asignado

Permite al chofer autenticado consultar su viaje activo junto con los datos de la guía y del vehículo asignado.

- **URL:** `GET /carga-uy/api/chofer/viaje-asignado`

- **Autenticación requerida:** Sí (`Authorization: Bearer <token>`, Rol: `DRIVER`)


### Cabeceras de la petición

| Cabecera | Valor | Descripción |
| :--- | :--- | :--- |
| `Authorization` | `Bearer <JWT_TOKEN>` | Token JWT obtenido en `POST /api/auth/login` |
| `Accept` | `application/json` | Respuesta en formato JSON |

### Códigos de respuesta HTTP

| Código | Cuándo |
| :--- | :--- |
| `200 OK` | El chofer tiene un viaje asignado |
| `204 No Content` | El chofer está autenticado pero no tiene ningún viaje asignado |
| `401 Unauthorized` | Token ausente, inválido o vencido (`MISSING_TOKEN` / `INVALID_TOKEN`) |
| `403 Forbidden` | El usuario autenticado no tiene el rol `DRIVER` (`FORBIDDEN`) |

### Ejemplo de respuesta (`200 OK`)

```json
{
  "tripId": 101,
  "guideId": 5001,
  "status": "ASSIGNED",
  "version": 1,
  "origin": "Puerto de Montevideo",
  "destination": "Planta Durazno - Ruta 5 Km 183",
  "clientIndustry": "Forestal / Celulosa",
  "cargoVolume": 28.50,
  "guideAt": "2026-10-18T08:30:00-03:00",
  "vehicle": {
    "licensePlate": "ATP 1234",
    "brand": "Scania",
    "model": "R450",
    "loadCapacity": 30.00
  }
}

```

* `status`: `ASSIGNED` | `IN_PROGRESS` | `FINISHED`.
* `loadCapacity`: capacidad máxima del vehículo en $\text{m}^3$/toneladas, usada también por la app móvil para validar volúmenes antes de guardar eventos sin conexión.

---

## 2. Registrar eventos de viaje (idempotente)

Permite sincronizar uno o varios eventos registrados por el chofer en ruta (con o sin conexión). Cada evento lleva un `id` (`UUID`) generado en el dispositivo móvil. Si el mismo `UUID` se recibe más de una vez, el servidor no duplica la fila en `trip_event` y responde `DUPLICATE`.

* **URL:** `POST /carga-uy/api/chofer/eventos`
* **Autenticación requerida:** Sí (`Authorization: Bearer <token>`, Rol: `DRIVER`)
* **Content-Type:** `application/json`

### Cuerpo de la petición (lote de eventos)

```json
{
  "events": [
    {
      "id": "b4e8c12a-7f62-4b21-99e1-23847f912b3c",
      "tripId": 101,
      "type": "TRIP_START",
      "eventAt": "2026-10-18T10:30:00-03:00",
      "volume": null,
      "description": null
    }
  ]
}

```

*(También se acepta enviar un objeto de evento individual en la raíz del JSON para pruebas rápidas).*

### Tipos de evento (`type`)

Coinciden con el `enum` `trip_event_type` de la base de datos:

| Tipo | Cuándo es válido | Campos adicionales | Efecto sobre el viaje |
| --- | --- | --- | --- |
| `TRIP_START` | Viaje en estado `ASSIGNED` | — | Pasa a `IN_PROGRESS` |
| `PARTIAL_LOAD` | Viaje en estado `IN_PROGRESS` | `volume > 0` (sin superar `loadCapacity`) | Suma al volumen actual |
| `PARTIAL_UNLOAD` | Viaje en estado `IN_PROGRESS` | `volume > 0` (sin superar carga actual) | Resta del volumen actual |
| `INCIDENT` | Viaje en estado `ASSIGNED` o `IN_PROGRESS` | `description` obligatoria | Mantiene el estado |
| `TRIP_END` | Viaje en estado `IN_PROGRESS` | — | Pasa a `FINISHED` |

### Respuesta (`200 OK`)

```json
{
  "results": [
    {
      "id": "b4e8c12a-7f62-4b21-99e1-23847f912b3c",
      "result": "CREATED",
      "error": null
    }
  ]
}

```

Valores posibles de `result`:

* `CREATED`: insertado por primera vez. La app marca el evento como `SENT`.
* `DUPLICATE`: el `UUID` ya existía en `trip_event` (idempotencia). La app marca el evento como `SENT`.
* `REJECTED`: rechazado por regla de negocio (`INVALID_TRANSITION`, `VOLUME_EXCEEDED`, `VOLUME_REQUIRED`, `INCIDENT_DESCRIPTION_REQUIRED`, `TRIP_NOT_FOUND`). La app lo marca como `REJECTED` y no lo reintenta.

### Códigos de estado HTTP

| Código | Cuándo |
| --- | --- |
| `200 OK` | Lote o evento procesado (ver `results` para el estado de cada evento) |
| `400 Bad Request` | Cuerpo JSON faltante o inválido |
| `401 Unauthorized` | Token ausente, inválido o vencido |
| `403 Forbidden` | El usuario no tiene rol `DRIVER` o intenta registrar eventos sobre un viaje de otro chofer (`FORBIDDEN_TRIP_ACCESS`) |

```

```
