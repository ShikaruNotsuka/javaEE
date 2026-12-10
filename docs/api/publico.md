# Información pública — CU-24 y CU-25

Base: `/carga-uy/api/public`. Ambos endpoints son `GET`, devuelven `application/json` y están marcados `@PermitAll`: no requieren cuenta, cookie ni JWT. Las respuestas exitosas llevan `Cache-Control: no-store`.

Desde `index.html` se accede sin login a `publico.html` (cifras agregadas) y `permisos.html` (consulta puntual por RUT). Las pantallas consultan la base real; no usan el modo demo ni las sesiones de frontoffice/backoffice.

## CU-25 — Permisos por RUT

`GET /public/companies/{registrationNumber}/permits`

`registrationNumber` es un RUT de **12 dígitos ASCII**, sin puntos ni guiones. Se recortan espacios exteriores y se consulta por igualdad exacta, con parámetros SQL. Se valida el formato, sin certificar el dígito verificador ante DGI.

```json
{
  "enabled": true,
  "permitsStatus": "VALID"
}
```

Estos son los **únicos dos campos** de la respuesta. `enabled` representa `company.active`; no se deduce de la vigencia de sus vehículos. El modelo actual no tiene un permiso propio de empresa: `permitsStatus` resume los permisos de **todos sus vehículos registrados**.

| `permitsStatus` | Significado |
|---|---|
| `VALID` | Hay al menos un permiso y todos están vigentes. |
| `EXPIRED` | Al menos un permiso venció, aunque otros estén vigentes o comiencen en el futuro. |
| `NOT_YET_VALID` | Ninguno venció, pero al menos uno todavía no comenzó. |
| `NO_PERMITS` | No hay vehículos con permisos registrados; no se afirma que estén vigentes. |

Las fechas de inicio y vencimiento se interpretan como días de **America/Montevideo**, igual que en la gestión de vehículos: el permiso es válido durante todo su día de vencimiento y desde el comienzo de su día de inicio. La ITV no integra este resumen de permisos; sí se considera en la cifra de vehículos habilitados de CU-24.

No se devuelven RUT, identificadores internos, nombres, direcciones, cantidad o lista de vehículos, matrículas, números o fechas de permisos, choferes ni usuarios. La habilitación y la vigencia se presentan por separado: una empresa inactiva puede conservar permisos vigentes, y una activa puede tener permisos vencidos.

| HTTP | `error` | Situación |
|---|---|---|
| 400 | `INVALID_REGISTRATION_NUMBER` | El RUT no tiene el formato esperado. |
| 404 | `COMPANY_NOT_FOUND` | No existe una empresa registrada con ese RUT, incluso si hay una solicitud pendiente. |

Los errores tienen solo `error` y `message`, por ejemplo:

```json
{"error":"COMPANY_NOT_FOUND","message":"No se encontró una empresa registrada con ese RUT."}
```

## CU-24 — Cifras nacionales agregadas

`GET /public/statistics?year=2026`

`year` es opcional: por defecto, el año actual de Uruguay. Acepta cuatro dígitos entre 2000 y el año actual; otro valor devuelve `400 INVALID_YEAR`. No se ofrecen filtros por empresa, RUT, vehículo, chofer, rubro, ubicación ni intervalos de fechas arbitrarios.

Ejemplo de noviembre de 2026 (se abrevió el arreglo de meses):

```json
{
  "minimumCompanyCount": 5,
  "snapshotDate": "2026-11-06",
  "year": 2026,
  "enabledCompanies": {"count": 8, "suppressed": false},
  "enabledVehicles": {"count": null, "suppressed": true},
  "completedTrips": [
    {"period": "2026-01", "count": null, "suppressed": true},
    {"period": "2026-02", "count": 31, "suppressed": false}
  ]
}
```

| Campo | Regla |
|---|---|
| `minimumCompanyCount` | Umbral fijo de publicación: 5 empresas distintas. |
| `snapshotDate` | Día de la consulta en Uruguay, `YYYY-MM-DD`. |
| `year` | Año solicitado para los viajes. |
| `enabledCompanies` | Cantidad actual de empresas con `active = true`. Se publica si hay al menos cinco. |
| `enabledVehicles` | Cantidad actual de vehículos de empresas activas, con permiso iniciado, permiso no vencido e ITV no vencida. Se publica si esos vehículos pertenecen a por lo menos cinco empresas distintas. |
| `completedTrips` | Un elemento por mes cerrado del año solicitado, ordenado por `period` (`YYYY-MM`). Cada cantidad requiere cinco empresas, cinco vehículos y cinco choferes distintos que hayan contribuido a los viajes de ese mes. |

Cada agregado contiene **solo** `count` (entero o `null`) y `suppressed` (booleano); cada agregado mensual agrega únicamente `period`. Un grupo por debajo del umbral devuelve siempre `count: null, suppressed: true`, **también si está vacío**. No se publican sus cantidades reales, cantidad de contribuyentes, motivos detallados de supresión, identificadores o listas. El servidor aplica la supresión antes de construir la respuesta.

### Umbral elegido y justificación

Se eligió **k = 5 empresas distintas** como mínimo operativo: varias filas o muchos viajes de una sola empresa no habilitan una publicación. El umbral reduce la posibilidad de atribuir cifras a un operador pequeño y permite publicar cifras útiles cuando hay un conjunto suficiente de participantes. En viajes se requieren además cinco vehículos y cinco choferes distintos para no atribuir el movimiento a una sola persona o unidad. Es una regla de minimización para esta entrega, no una garantía de anonimato frente a cualquier información externa.

Se publica un único ámbito **nacional**, porque el modelo actual no dispone de departamentos/rubros de empresa normalizados. No se infieren categorías desde domicilios o nombres. Se suprimen grupos vacíos y pequeños de la misma forma y no se publica un total anual ni subtotales complementarios que permitan reconstruir meses reservados por resta. Los meses son fijos y cerrados; no se permiten consultas de días o intervalos solapados. Las cifras actuales de empresas y vehículos son independientes del año seleccionado.

Un viaje se cuenta una sola vez, por su **primer evento `TRIP_END`**: los servicios actuales calculan el estado a partir de eventos y el campo Java `Trip.status` es transitorio. Se usa el mes de finalización en Uruguay, no la fecha de la guía, y se eliminan duplicados de finalización por viaje. Los viajes históricos siguen contando aunque la empresa esté actualmente inactiva. El mes en curso y los meses futuros se excluyen; en enero el año actual devuelve `completedTrips: []`. Los años anteriores devuelven doce meses, con los grupos pequeños reservados.

## Pruebas y reproducción

Desde la raíz del repositorio:

```powershell
.\mvnw.cmd clean verify
node --test tests/web/*.test.cjs
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test-public-api.ps1
```

La última orden necesita Docker y Node. Construye la imagen del repositorio, crea PostgreSQL y WildFly en un proyecto Compose con nombre único y publica solo `127.0.0.1:18080`. Usa una base **descartable** `public_api_test` en memoria, con las migraciones existentes y los datos de `tests/integration/public-information.sql`; no conecta ni modifica la base de desarrollo. No necesita modificar `.env` ni introducir migraciones. Al terminar elimina sus contenedores y su red. Puede usarse `-Port 18090` si el puerto está ocupado o `-SkipBuild` para reutilizar la última imagen de pruebas.

Con `-KeepRunning` conserva el entorno si las pruebas pasan y muestra la URL y la orden exacta para detenerlo. Los RUT de prueba son `900000000001` (habilitada, permisos vigentes), `900000000006` (inactiva, con un permiso vencido y otro vigente), `900000000007` (sin permisos), `900000000008` (inicio futuro) y `999999999999` (inexistente).

Las pruebas comprueban los límites de cuatro/cinco contribuyentes, grupos vacíos, supresión por chofer único, permisos e ITV, meses de Uruguay, eventos duplicados, estados de empresa y permisos, errores, acceso anónimo/con token inválido y listas exactas de campos JSON. Las pruebas Java fijan el reloj para cubrir el cambio de día y enero. Las pantallas también cubren errores de conexión, carga y respuestas obsoletas al editar una consulta.

## Alcance de la semana 04

Implementación de Lucas sobre `main` (`d458f26`), siguiendo `docs/briefs/semana-04/lucas.md` y `_plan.md`. No requiere F0 ni cambios de esquema; mantiene libre la numeración de migraciones. La validación se realiza en Docker local, según la pausa del despliegue en Antel. El PR debe recibir una revisión aprobada antes de mergearse y luego se debe volver a probar `main` en Docker.
