# CU-22 — Monitoreo de viajes

Base: `/carga-uy/api/monitoring/trips`. JSON con campos en inglés. Ambas operaciones requieren un JWT de usuario con rol **OFFICIAL**, verificado por el filtro y nuevamente por `MonitoringBean`. Un responsable, chofer, administrador o autoridad sin ese rol recibe **403**, y un visitante sin token recibe **401**. Las respuestas exitosas llevan `Cache-Control: no-store`.

## Listado paginado

`GET /monitoring/trips?status=&companyId=&from=&to=&page=0&size=20`

| Parámetro | Regla |
|---|---|
| `status` | Opcional: `IN_PROGRESS`, `ASSIGNED` o `FINISHED`, en mayúsculas. Vacío equivale a todos. |
| `companyId` | Opcional: ID positivo de empresa. Incluye empresas inactivas para consultar su historial. Un ID válido sin viajes devuelve una página vacía. |
| `from`, `to` | Opcionales, fecha de la guía en formato estricto `YYYY-MM-DD`, con ambos días incluidos en `America/Montevideo`. Se permite un solo extremo. `from` debe ser menor o igual a `to`. |
| `page` | Índice desde 0; por defecto 0. Entero no negativo. Se rechaza si el desplazamiento excede el máximo de JPA. |
| `size` | De 1 a 100; por defecto 20. |

Un filtro inválido devuelve `400 {"error":"VALIDATION_ERROR","message":"…"}` antes de ejecutar consultas. Las fechas admiten años de 0001 a 9998. Una página posterior al final mantiene su `page` y devuelve `items: []` con el `total` real.

```json
{
  "items": [{
    "id": 31,
    "status": "IN_PROGRESS",
    "company": {"id": 2, "tradeName": "Transportes del Norte", "registrationNumber": "210000000020", "active": true},
    "vehicle": {"id": 5, "licensePlate": "SAB 1234"},
    "guide": {"id": 7, "origin": "Paysandú", "destination": "Montevideo", "clientIndustry": "Granos", "cargoVolume": 12.5, "guideAt": "2026-11-12T08:00:00-03:00"},
    "startedAt": "2026-11-12T09:00:00-03:00",
    "finishedAt": null
  }],
  "page": 0,
  "size": 20,
  "total": 1
}
```

Todas las fechas de respuesta son cadenas **ISO 8601 con offset**, o `null` cuando no se registraron. La pantalla las presenta en horario de Uruguay. `cargoVolume` conserva el valor y la unidad del modelo existente.

### Estado y orden

El estado se calcula desde los eventos persistidos: la presencia de `TRIP_END` implica `FINISHED`; si no hay finalización y hay `TRIP_START`, `IN_PROGRESS`; sin ambos eventos, `ASSIGNED`. No se utiliza `Trip.status`, que es transitorio, ni el campo SQL heredado, que los servicios actuales no actualizan. `startedAt` y `finishedAt` corresponden al primer evento de cada tipo; los duplicados no multiplican viajes.

Orden estable: **en curso → asignados → finalizados**, y dentro de cada estado, fecha de la guía descendente e ID descendente como desempate. Los filtros y la paginación se aplican en PostgreSQL. El listado hace **dos consultas escalares** (cantidad y página), independientemente del número de viajes; no carga entidades ni ejecuta consultas dentro de un bucle por viaje.

## Detalle

`GET /monitoring/trips/{id}`

Devuelve los siguientes cinco campos:

| Campo | Contenido |
|---|---|
| `trip` | El mismo DTO del listado, incluida la guía. |
| `events` | Array de `{id, type, eventAt, volume, description, photoUrl}`. Orden por fecha e ID ascendentes. |
| `weighings` | Array de `{id, nodeId, nodeName, tollName, recordedWeight, recordedAt}`. Orden por fecha e ID ascendentes. El peso conserva la unidad almacenada; esta tarea no resuelve la decisión de unidades del plan. |
| `lastPosition` | `{id, nodeId, nodeName, latitude, longitude, recordedAt}`, o `null`. Se selecciona la posición más nueva del viaje, con ID como desempate. |
| `cases` | Array de `{id, caseType, status, evidence, originatedAt, deadlineAt}`. Orden por detección e ID descendentes. Informa el estado actual, sin modificar ni resolver casos. |

Los arrays vacíos son `[]`. Un viaje inexistente devuelve `404 NOT_FOUND`; un identificador numérico no positivo, `400 VALIDATION_ERROR`. Todos los registros deben tener `trip_id` igual al viaje consultado: no se atribuyen pesajes, posiciones o casos sin viaje solo porque compartan el vehículo. Esto evita mezclar historiales de distintos recorridos.

El detalle hace **cinco consultas escalares** en total: viaje/guía, eventos, pesajes, última posición y casos. La consulta de posición se limita a una fila en la base. No serializa entidades JPA, usuarios, contraseñas, credenciales de nodos ni claves de deduplicación.

## Pantalla y enlaces con CU-23

`frontoffice/funcionarios/monitoreo.html`, disponible en el menú del funcionario. Incluye filtros, paginación, enlaces al detalle mediante `?tripId=`, navegación atrás/adelante, errores y estados vacíos. Usa el listado de empresas del funcionario para el selector. Los eventos y los pesajes forman una sola línea de tiempo.

La bandeja de Nicolás C todavía no está en `main` al preparar esta entrega. Los casos se consultan directamente desde las tablas actuales, compatibles con el respaldo indicado en el plan (`GET /inspection-cases?vehicleId=`), sin depender de las operaciones de resolución de CU-23a. Cuando exista `frontoffice/funcionarios/infracciones.html`, se mostrarán enlaces **Abrir en Infracciones** con `caseId`, `tripId` y `vehicleId`. La pantalla comprueba que la página exista antes de ofrecerlos; mientras tanto los casos y sus estados se ven completos en el monitoreo. Si CU-23b adopta otra ruta, se ajusta el punto `inbox` en `monitoreo.js`.

El menú compartido en `api.js` agregó únicamente la entrada `funcionario-monitoreo` y conservó Solicitudes y empresas. Las entradas de Infracciones (Nicolás C) y Fiscalización (Mateo) permanecen a cargo de sus respectivas tareas; no se agregaron rutas ficticias a esos menús.

## Pruebas reproducibles

```powershell
.\mvnw.cmd clean verify
node --test tests/web/*.test.cjs
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test-monitoring-api.ps1
```

La integración crea un proyecto Docker con nombre único y una base `monitoring_api_test` descartable en memoria. Aplica las migraciones actuales y `tests/integration/monitoring-information.sql`, y publica WildFly únicamente en `127.0.0.1:18080`. No toca `.env`, la base de desarrollo ni los contenedores de otros proyectos. Requiere Docker y Node. Puede elegirse otro puerto con `-Port 18090`, reutilizar la última imagen con `-SkipBuild`, o conservar el entorno para revisión con `-KeepRunning` (muestra cómo detenerlo).

Los datos cubren dos empresas, una inactiva, tres estados, más de una página, límites de día de Uruguay, eventos, pesajes, posiciones y casos, y registros sin `trip_id` que deben excluirse. Las pruebas comprueban también el rechazo de responsables/administradores/autoridades, errores de entrada, fechas ISO y páginas fuera de rango. El EJB y el filtro tienen pruebas separadas para la autorización y la cantidad constante de consultas.

Para revisar la pantalla con la base de integración conservada: entrar en el portal como `official@monitoring.example.invalid` con la contraseña de desarrollo `Demo1234`, y luego abrir Monitoreo de viajes. Estas cuentas se crean únicamente en la base descartable. También hay un modo demo explícito en el portal (rol Funcionario) que no hace peticiones de datos al servidor.

Los extras CU-22c (sin señal) y mapa no integran esta entrega: aún falta `last_seen_at` en el esquema de nodos de `main` y la definición de asociación entre nodo y vehículo.
