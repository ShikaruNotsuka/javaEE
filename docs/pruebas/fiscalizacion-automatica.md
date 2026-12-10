# Casos de Prueba Funcionales: Fiscalización Automática (CU-07 a CU-10 y Desvío de Ruta CU-18c)

Este documento especifica los casos de prueba funcionales para los flujos de **consulta de pesajes (`CU-07`)**, **detección de exceso de carga (`CU-08`)**, **vehículo sin habilitación o ITV vigente (`CU-09`)**, **viaje sin guía (`CU-10`)** y **detección de desvío de ruta con IDE y OSRM (`CU-18c`)**, junto con su automatización reproducible sobre los datos de [`scripts/dev/seed-fiscalizacion.sql`](../../scripts/dev/seed-fiscalizacion.sql).

---

## Ejecución de la Suite Automatizada

1. **Pruebas unitarias y de componente del motor EJB y cliente de balanzas/ruteo (JUnit 5):**
   ```powershell
   .\mvnw.cmd test
   ```
   Ejecuta:
   - `InspectionDetectionBeanTest` (cubre todos los caminos de `CU-08`, `CU-09`, `CU-10` y `CU-18c` desvío de ruta + cambio de umbrales `CU-18` + idempotencia + modo degradado).
   - `ScaleClientBeanTest` y `ScaleRestResourceTest` (cubre `CU-07`: pesaje correcto, balanza caída `503` en modo degradado y duplicados).
   - `GeoRoutingClientBeanTest` (cubre geocodificación IDE `direcUnica`, ruteo OSRM, distancia punto-polilínea y modo degradado).

2. **Pruebas de integración de extremo a extremo con base de datos y datos de `seed-fiscalizacion.sql`:**
   ```powershell
   powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test-fiscalizacion-api.ps1
   ```
   Levanta un entorno descartable con todas las migraciones (hasta `000011`), carga `seed-chofer-demo.sql`, `seed-nodes.sql`, `seed-fiscalizacion-support.sql` y `seed-fiscalizacion.sql`, y ejecuta [`tests/integration/fiscalizacion-api.test.cjs`](../../tests/integration/fiscalizacion-api.test.cjs).

---

## 1. CU-07 — Consultar Pesajes

### Caso FT-CU07-01: Consulta e ingesta de pesaje correcto desde balanza periférica
- **ID:** `FT-CU07-01`
- **Precondición (con datos):**
  - Nodo periférico `id = 1`, `name = 'Balanza Ruta 1 - Nodo 1'`, `node_type = 'SCALE'`, `active = true`, `base_url = 'http://carga-mocks:8081'`.
  - Credencial del central configurada (`SCALE_CLIENT_KEY`).
  - Vehículo registrado con matrícula `FISC 0801` (`weight = 12000.00 kg`, `load_capacity = 30000.00 kg`) y viaje activo (`TRIP_START`).
  - La balanza reporta un pesaje en `Peaje Pando` con `recordedWeight = 39000.00 kg` y `recordedAt = 2026-11-19T12:00:00Z`.
- **Pasos:**
  1. El componente central consulta `GET /balanzas/pesajes?licensePlate=FISC%200801&date=2026-11-19` enviando cabecera `Authorization: Central <SCALE_CLIENT_KEY>` (o se dispara `WeighingBean.fetchAndSaveWeighings`).
  2. `WeighingBean` procesa el DTO devuelto por `ScaleClientBean`, asocia el vehículo y el viaje activo, y persiste el registro en `weighing`.
- **Resultado esperado:**
  - El pesaje se persiste en la tabla `weighing` con `license_plate = 'FISC 0801'`, `recorded_weight = 39000.00`, `peripheral_node_id = 1` y el `vehicle_id` / `trip_id` correspondientes.
  - Se dispara el evento post-commit para la evaluación automática de fiscalización.
- **Resultado obtenido:**
  - **OK (Aprobado).** El pesaje se persiste correctamente en `weighing` vinculado al vehículo y viaje activo, y el endpoint responde `200 OK`.

---

### Caso FT-CU07-02: Balanza caída o inalcanzable (Modo degradado)
- **ID:** `FT-CU07-02`
- **Precondición (con datos):**
  - Nodo periférico `SCALE` activo cuya URL responde `503 Service Unavailable` (`{"error": "Service Unavailable (Simulated Scale Outage)", "nodeType": "SCALE"}`) o supera el timeout de conexión (4 segundos).
- **Pasos:**
  1. Activar la simulación de caída en el nodo de balanza (`/control/toggle-outage` o `outage = true` en `/balanza/config`).
  2. Invocar la consulta de pesajes desde el componente central (`ScaleClientBean.fetchWeighings("FISC 0801", LocalDate.now())` o `WeighingBean.scheduledFetchAndSaveWeighings()`).
- **Resultado esperado:**
  - El componente central captura la falla HTTP `503` o excepción de red, registra un aviso (`WARNING`) de **Modo degradado** en el log del servidor, devuelve una lista vacía `[]` y **no propaga excepción no controlada** ni interrumpe el resto de los viajes o balanzas activas.
- **Resultado obtenido:**
  - **OK (Aprobado).** `ScaleClientBean` registra `Modo degradado: La balanza respondió 503 Service Unavailable` y retorna lista vacía sin abortar la transacción.

---

### Caso FT-CU07-03: Pesaje duplicado (Idempotencia en la ingesta)
- **ID:** `FT-CU07-03`
- **Precondición (con datos):**
  - Ya existe en la tabla `weighing` un registro para `(license_plate = 'FISC 0801', peripheral_node_id = 1, recorded_at = '2026-11-19T12:00:00Z')` con `recorded_weight = 50000.00`.
- **Pasos:**
  1. La balanza vuelve a entregar en el siguiente ciclo de sondeo el mismo pesaje (`licensePlate = 'FISC 0801'`, `peripheralNodeId = 1`, `recordedAt = '2026-11-19T12:00:00Z'`).
  2. `WeighingBean` verifica la existencia previa mediante la clave natural `(license_plate, peripheral_node_id, recorded_at)` y el índice único `uq_weighing_node_plate_recorded_at`.
- **Resultado esperado:**
  - El pesaje repetido se ignora de forma idempotente: no se inserta una segunda fila en `weighing` ni se dispara una evaluación duplicada.
- **Resultado obtenido:**
  - **OK (Aprobado).** La cantidad de filas en `weighing` para ese nodo, matrícula e instante permanece en `1`.

---

## 2. CU-08 — Detectar Exceso de Carga (`OVERWEIGHT`)

### Caso FT-CU08-01: Pesaje por debajo del umbral máximo permitido
- **ID:** `FT-CU08-01`
- **Precondición (con datos):**
  - Vehículo `FISC 0801` con `weight = 12000.00 kg` y `load_capacity = 30000.00 kg` (máximo base = `42000.00 kg`).
  - Parámetro vigente `OVERWEIGHT_TOLERANCE_KG = 0 kg`.
  - Viaje activo con guía válida.
  - Pesaje registrado con `recorded_weight = 40500.00 kg` (`1500 kg` por debajo del límite).
- **Pasos:**
  1. Evaluar el pesaje mediante `POST /api/inspection-cases/evaluate/weighing/{id}` (o `InspectionDetectionBean.evaluateWeighing`).
- **Resultado esperado:**
  - No se genera ningún caso de tipo `OVERWEIGHT` (`[]`).
- **Resultado obtenido:**
  - **OK (Aprobado).** La evaluación devuelve `0` casos de exceso de carga.

---

### Caso FT-CU08-02: Pesaje exactamente en el umbral máximo permitido (caso borde)
- **ID:** `FT-CU08-02`
- **Precondición (con datos):**
  - Vehículo `FISC 0801` con máximo base `42000.00 kg` (`12000.00 + 30000.00`) y tolerancia vigente `OVERWEIGHT_TOLERANCE_KG = 0 kg`.
  - Pesaje registrado con `recorded_weight = 42000.00 kg` (exactamente igual al máximo permitido).
- **Pasos:**
  1. Evaluar el pesaje mediante `POST /api/inspection-cases/evaluate/weighing/{id}`.
- **Resultado esperado:**
  - Como `recordedWeight <= maxAllowed` (`42000.00 <= 42000.00`), **no** se genera caso `OVERWEIGHT`.
- **Resultado obtenido:**
  - **OK (Aprobado).** No se abre caso de infracción en el valor exacto del límite.

---

### Caso FT-CU08-03: Pesaje por encima del umbral máximo permitido
- **ID:** `FT-CU08-03`
- **Precondición (con datos):**
  - Vehículo `FISC 0801` (`weight = 12000.00 kg`, `load_capacity = 30000.00 kg`, máximo permitido = `42000.00 kg`) de `seed-fiscalizacion.sql`.
  - Pesaje en `DEMO-CU-08` con `recorded_weight = 50000.00 kg` (exceso de `8000.00 kg`).
- **Pasos:**
  1. Ejecutar `POST /api/inspection-cases/evaluate` con rol `OFFICIAL`, `AUTHORITY` o `ADMINISTRATOR`.
  2. Consultar `GET /api/inspection-cases?caseType=OVERWEIGHT&vehicleId={fisc0801Id}`.
- **Resultado esperado:**
  - Se crea un único caso con `caseType = 'OVERWEIGHT'`, `status = 'DETECTED'`, `dedupKey = 'OVERWEIGHT:WEIGHING:{weighingId}'`, evidencia que detalla `peso registrado = 50000.00, maximo permitido = 42000.00 ..., exceso = 8000.00` y una actuación `CASE_DETECTED` en `inspection_case_action`.
  - Si se vuelve a ejecutar `/evaluate`, el caso no se duplica.
- **Resultado obtenido:**
  - **OK (Aprobado).** Se genera exactamente 1 caso `OVERWEIGHT` con su evidencia y acción en `inspection_case_action`.

---

### Caso FT-CU08-04: Evaluación de exceso de carga después de cambiar el umbral (`CU-18`)
- **ID:** `FT-CU08-04`
- **Precondición (con datos):**
  - Vehículo `FISC 0801` con máximo base `42000.00 kg`.
  - Pesaje nuevo `W1` con `recorded_weight = 44500.00 kg` (`2500 kg` sobre la base).
- **Pasos:**
  1. El administrador actualiza el parámetro `PUT /api/admin/inspection-parameters/OVERWEIGHT_TOLERANCE_KG` con `{"value": 3000}` (nuevo máximo permitido = `42000 + 3000 = 45000 kg`).
  2. Se evalúa el pesaje `W1` (`44500.00 kg`).
  3. A continuación, el administrador reduce el umbral con `PUT /api/admin/inspection-parameters/OVERWEIGHT_TOLERANCE_KG` a `{"value": 1000}` (nuevo máximo permitido = `43000 kg`).
  4. Se vuelve a evaluar el pesaje `W1` (`44500.00 kg`).
- **Resultado esperado:**
  - En el paso 2 (con tolerancia `3000 kg`), `44500 <= 45000`: **no** genera caso.
  - En el paso 4 (tras bajar la tolerancia a `1000 kg` sin redesplegar), `44500 > 43000`: **sí** genera el caso `OVERWEIGHT` con exceso de `1500.00 kg`, y el cambio de parámetro queda auditado en `inspection_parameter` y `audit_log`.
- **Resultado obtenido:**
  - **OK (Aprobado).** El motor toma inmediatamente el nuevo umbral vigente (`valid_until IS NULL`) sin necesidad de reiniciar ni redesplegar.

---

## 3. CU-09 — Detectar Vehículo sin Habilitación o ITV Vigente (`EXPIRED_PERMIT`)

### Caso FT-CU09-01: Vehículo con permiso nacional de circulación e ITV vigentes
- **ID:** `FT-CU09-01`
- **Precondición (con datos):**
  - Vehículo `FISC 0801` con `permit_start_at = hoy - 1 mes`, `permit_expiration_at = hoy + 1 año` e `itv_expiration_at = hoy + 1 año`.
  - Viaje activo con evento `TRIP_START` o pesaje dentro de rango.
- **Pasos:**
  1. Evaluar la actividad del vehículo mediante `POST /api/inspection-cases/evaluate`.
- **Resultado esperado:**
  - No se genera ningún caso `EXPIRED_PERMIT` para el vehículo `FISC 0801`.
- **Resultado obtenido:**
  - **OK (Aprobado).** `0` casos `EXPIRED_PERMIT` para `FISC 0801`.

---

### Caso FT-CU09-02: Vehículo con permiso nacional de circulación vencido
- **ID:** `FT-CU09-02`
- **Precondición (con datos):**
  - Vehículo `FISC 0902` (`seed-fiscalizacion.sql`) con `permit_number = 'PNC-FISC-0902'`, `permit_expiration_at = ayer` e `itv_expiration_at = hoy + 1 año`.
  - Viaje activo y posición de tracking registrada en `(-34.8500, -56.1800)`.
- **Pasos:**
  1. Ejecutar `POST /api/inspection-cases/evaluate`.
  2. Consultar los casos del vehículo `FISC 0902`.
- **Resultado esperado:**
  - Se genera un caso `EXPIRED_PERMIT` con `dedupKey = 'EXPIRED_PERMIT:VEHICLE:{vId}:TRIP:{tId}'` y evidencia indicando `permiso nacional de circulacion (PNC-FISC-0902) vencido el ...`.
- **Resultado obtenido:**
  - **OK (Aprobado).** Caso `EXPIRED_PERMIT` creado con motivo de permiso vencido y deduplicado por vehículo y viaje.

---

### Caso FT-CU09-03: Vehículo con ITV vencida en actividad
- **ID:** `FT-CU09-03`
- **Precondición (con datos):**
  - Vehículo `FISC 0901` (`seed-fiscalizacion.sql`) con `itv_expiration_at = ayer` y permiso vigente.
  - Viaje activo con guía `Origen demo CU-09 -> Destino demo CU-09` y posición de tracking en `(-34.9011, -56.1645)`.
- **Pasos:**
  1. Ejecutar `POST /api/inspection-cases/evaluate`.
  2. Consultar los casos del vehículo `FISC 0901`.
- **Resultado esperado:**
  - Se genera un único caso `EXPIRED_PERMIT` con evidencia `sin habilitacion vigente: ITV vencida el ...`.
- **Resultado obtenido:**
  - **OK (Aprobado).** Caso `EXPIRED_PERMIT` generado y vinculado al viaje y a la posición de tracking de `FISC 0901`.

---

## 4. CU-10 — Detectar Viaje sin Guía (`UNDECLARED_TRIP`)

### Caso FT-CU10-01: Actividad de vehículo con viaje activo y guía válida
- **ID:** `FT-CU10-01`
- **Precondición (con datos):**
  - Vehículo `FISC 0901` (o `FISC 1801`) con viaje en estado `IN_PROGRESS` (posee evento `TRIP_START` y no posee `TRIP_END`) y guía asociada con origen, destino y `cargo_volume > 0`.
- **Pasos:**
  1. Evaluar las posiciones de tracking y pesajes de ese vehículo mediante `POST /api/inspection-cases/evaluate`.
- **Resultado esperado:**
  - No se genera ningún caso `UNDECLARED_TRIP` para ese vehículo.
- **Resultado obtenido:**
  - **OK (Aprobado).** El motor resuelve el viaje activo del vehículo (`resolveActiveTripForActivity`) y no abre caso de viaje sin guía.

---

### Caso FT-CU10-02: Movimiento (pesaje y posición GPS) de vehículo sin viaje activo
- **ID:** `FT-CU10-02`
- **Precondición (con datos):**
  - Vehículo `FISC 1001` (`seed-fiscalizacion.sql`) sin ningún viaje asignado.
  - Pesaje en balanza `DEMO-CU-10` (`9501.00 kg`) y posición de tracking en `(-34.8833, -56.1667)` en el día de hoy.
- **Pasos:**
  1. Ejecutar `POST /api/inspection-cases/evaluate`.
  2. Consultar los casos `UNDECLARED_TRIP` del vehículo `FISC 1001`.
- **Resultado esperado:**
  - Se genera **un único caso** `UNDECLARED_TRIP` para `FISC 1001` en el día (`dedupKey = 'UNDECLARED_TRIP:VEHICLE:{vId}:{YYYY-MM-DD}'`), aunque existan tanto un pesaje como múltiples posiciones de tracking sin viaje en esa fecha.
- **Resultado obtenido:**
  - **OK (Aprobado).** Se abre exactamente 1 caso `UNDECLARED_TRIP` deduplicado por vehículo y día.

---

## 5. CU-18c — Detección de Desvío de Ruta con IDE y OSRM (`ROUTE_DEVIATION`)

### Caso FT-CU18C-01: Posición de tracking dentro del umbral de desvío de ruta
- **ID:** `FT-CU18C-01`
- **Precondición (con datos):**
  - Vehículo `FISC 1801` con viaje activo `Puerto de Montevideo (-34.8833, -56.1667) -> Colonia del Sacramento (-34.4626, -57.8398)` y polilínea OSRM almacenada en `trip_route` por Ruta 1 (pasando por Libertad `-34.6750, -56.6180`).
  - Umbral vigente `ROUTE_DEVIATION_TOLERANCE_KM = 5.0 km`.
  - Posición de tracking `P1` en Libertad `(-34.6750, -56.6180)` (distancia a la polilínea = `0.00 km <= 5.0 km`).
- **Pasos:**
  1. Evaluar la posición `P1` mediante `POST /api/inspection-cases/evaluate/tracking/{p1Id}`.
- **Resultado esperado:**
  - No se genera caso `ROUTE_DEVIATION` (`[]`).
- **Resultado obtenido:**
  - **OK (Aprobado).** La distancia calculada a la polilínea es `0.00 km`, dentro del umbral vigente.

---

### Caso FT-CU18C-02: Posición de tracking fuera del umbral de desvío de ruta
- **ID:** `FT-CU18C-02`
- **Precondición (con datos):**
  - Mismo viaje activo de `FISC 1801` (Ruta 1: Montevideo $\rightarrow$ Colonia) con polilínea en `trip_route`.
  - Umbral vigente `ROUTE_DEVIATION_TOLERANCE_KM = 5.0 km` (o el valor por defecto `0 km`).
  - Posición de tracking `P2` en San José de Mayo `(-34.3375, -56.7136)`, que se encuentra a **~38,2 km** de distancia perpendicular respecto a la traza de Ruta 1 (`seed-fiscalizacion.sql`).
- **Pasos:**
  1. Evaluar la posición `P2` mediante `POST /api/inspection-cases/evaluate/tracking/{p2Id}` (o `POST /api/inspection-cases/evaluate`).
- **Resultado esperado:**
  - Se crea **un único caso por viaje** con `caseType = 'ROUTE_DEVIATION'`, `dedupKey = 'ROUTE_DEVIATION:TRIP:{tripId}'`, `tripId` y `trackingPositionId` asociados, y evidencia que indica las coordenadas del desvío, la distancia en km a la ruta calculada y el umbral vigente superado.
- **Resultado obtenido:**
  - **OK (Aprobado).** Se genera el caso `ROUTE_DEVIATION` para el viaje de `FISC 1801` con la evidencia completa y sin duplicarse ante nuevas posiciones desviadas del mismo viaje.

---

### Caso FT-CU18C-03: Reevaluación de desvío de ruta después de cambiar el umbral (`CU-18`)
- **ID:** `FT-CU18C-03`
- **Precondición (con datos):**
  - Viaje activo en Ruta 1 con polilínea en `trip_route`.
  - Posición de tracking `P_LEVE` en `(-34.6550, -56.6180)`, ubicada a **~2,22 km** al norte de la traza de Ruta 1 en Libertad.
  - Umbral inicial `ROUTE_DEVIATION_TOLERANCE_KM = 5.0 km`.
- **Pasos:**
  1. Con el umbral en `5.0 km`, evaluar la posición `P_LEVE` (`2.22 km <= 5.0 km`).
  2. El administrador modifica el umbral mediante `PUT /api/admin/inspection-parameters/ROUTE_DEVIATION_TOLERANCE_KM` con `{"value": 1.0}` (`1.0 km`).
  3. Evaluar nuevamente la posición `P_LEVE` (`2.22 km > 1.0 km`).
- **Resultado esperado:**
  - En el paso 1 (umbral `5.0 km`), no se genera caso.
  - En el paso 3 (nuevo umbral `1.0 km`), se genera inmediatamente el caso `ROUTE_DEVIATION` indicando que la distancia de `2.22 km` supera el umbral vigente de `1 km`.
- **Resultado obtenido:**
  - **OK (Aprobado).** El cambio de `ROUTE_DEVIATION_TOLERANCE_KM` en `CU-18` impacta en caliente en la regla `ROUTE_DEVIATION`.
