# API de viajes (B3)

> Feature `feature/api-viajes` · Responsable: Nicolás Hernández
> Lo usan **W1** (nueva guía + asignar) y **W4** (listado de viajes).

## Resumen

- El **responsable** crea una **guía** y el **viaje** asignado a un vehículo y a un chofer **de su empresa**, en **una sola transacción** (si algo falla, no se guarda nada).
- Lista los viajes de su empresa con su **estado**.
- Lista los **choferes** de su empresa, para armar el selector de la pantalla de alta.

Todos los endpoints requieren `Authorization: Bearer <token>` de un usuario **`RESPONSIBLE`** con empresa (ver `docs/auth.md`).
La empresa se toma **siempre del token**, nunca del cuerpo del pedido.

**URL base:** `http://localhost:8080/carga-uy/api`

---

## Endpoints

| Método | Ruta | Respuesta OK |
|---|---|---|
| `GET` | `/empresa/viajes` | **200** · viajes de la empresa (`[]` si no hay), del más nuevo al más viejo |
| `POST` | `/empresa/viajes` | **201** · el viaje creado, en la misma forma del listado |
| `GET` | `/empresa/choferes` | **200** · choferes activos de la empresa (`[]` si no hay) |

> `GET /empresa/choferes` es **nuevo** (no estaba en el plan): sirve para el selector de chofer de W1.
> Para el selector de vehículo, usar `GET /empresa/vehiculos` (B2, ver `docs/api/vehiculos.md`).

---

### `POST /empresa/viajes`

**Request**
```json
{
  "origin": "Puerto de Montevideo",
  "destination": "Planta Durazno",
  "clientIndustry": "Forestal",
  "cargoVolume": 20,
  "guideAt": "2026-12-01T08:00",
  "vehicleId": 3,
  "driverId": 4
}
```

| Campo | Tipo | Obligatorio | Notas |
|---|---|---|---|
| `origin` | texto (máx. 300) | Sí | |
| `destination` | texto (máx. 300) | Sí | |
| `clientIndustry` | texto (máx. 160) | Sí | Rubro del cliente de la carga |
| `cargoVolume` | número | Sí | Mayor que 0. Se redondea a 2 decimales |
| `guideAt` | texto `AAAA-MM-DDTHH:MM` | Sí | Hora de Montevideo. Es el formato de `<input type="datetime-local">`. No puede ser anterior a hoy |
| `vehicleId` | número | Sí | Un vehículo de **tu** empresa |
| `driverId` | número | Sí | Un usuario **DRIVER** de **tu** empresa (ver `GET