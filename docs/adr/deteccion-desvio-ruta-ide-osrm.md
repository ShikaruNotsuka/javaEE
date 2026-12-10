# ADR 02: Detección de Desvío de Ruta con IDE Uruguay (`direcUnica`), OSRM y Caché de Polilínea (`CU-18c`)

## Estado
* **Aceptado** (2026-11-19)

## Contexto
El sistema `carga.uy` permite al administrador configurar en caliente el umbral de tolerancia de desvío de ruta (`ROUTE_DEVIATION_TOLERANCE_KM`, de 0 a 571 km, mediante `CU-18`). Para que el motor de fiscalización automática evalúe si una posición de tracking GPS reportada por un nodo periférico (`CU-15`) se desvía de la ruta esperada de un viaje en curso, el cálculo debe seguir calles y rutas viales reales del territorio uruguayo (no una línea recta entre origen y destino).

Asimismo, dado que el sistema se despliega en la nube (**Antel Elastic Cloud**) bajo un esquema de cobro por consumo horario de recursos (*cloudlets* de RAM y CPU) y recibe pulsos GPS frecuentes, la solución debe minimizar las llamadas HTTP hacia servicios externos, evitar componentes de infraestructura pesados y operar en **modo degradado** si un servicio cartográfico externo no responde.

## Decisión
1. **Geocodificación de Origen y Destino con IDE Uruguay (`direcUnica`):**
   * Al crear la guía del viaje (`TripBean.create`), se geocodifican las direcciones de `origin` y `destination` consultando el servicio `direcUnica` de la Infraestructura de Datos Espaciales de Uruguay (`IDE_GEOCODE_URL`, por defecto `https://direcciones.ide.uy/api/v1/geocode/direcUnica`).
   * Las coordenadas resultantes (`origin_lat`, `origin_lon`, `destination_lat`, `destination_lon` en EPSG:4326) se persisten directamente en la tabla `guide` (migración `000011`).
2. **Cálculo y Caché de Ruta Vial con OSRM (`trip_route`):**
   * Dado que los servicios de ruta de IDE devuelven coordenadas vacías, el trazado vial se solicita una única vez por viaje a **OSRM** (`ROUTING_URL`, por defecto `https://router.project-osrm.org`).
   * La polilínea obtenida se almacena en la tabla `trip_route` (`trip_id` único). Todas las posiciones GPS posteriores del mismo viaje reutilizan la polilínea desde PostgreSQL sin realizar nuevas peticiones HTTP externas.
3. **Evaluación Geométrica Liviana en Java (`ROUTE_DEVIATION`):**
   * En `InspectionDetectionBean.evaluateTrackingEntity`, por cada posición GPS de un viaje activo con guía válida se calcula en memoria la **distancia mínima punto-segmento** (en kilómetros, mediante proyección equirectangular local y fórmula de Haversine) entre la posición reportada y los segmentos de la polilínea de `trip_route`.
   * Si la distancia mínima supera el umbral vigente `ROUTE_DEVIATION_TOLERANCE_KM` (consultado en `inspection_parameter` priorizando `valid_until IS NULL`), se registra un único caso `ROUTE_DEVIATION` por viaje (`dedup_key = 'ROUTE_DEVIATION:TRIP:' + tripId`) con la evidencia detallada.
4. **Modo Degradado:**
   * Si IDE u OSRM fallan, superan el *timeout* (3–4 s) o no devuelven coordenadas/polilínea válidas, el sistema registra un aviso (`WARNING`) en el log y saltea la regla `ROUTE_DEVIATION` para ese viaje sin bloquear el alta de la guía ni la ingesta de posiciones GPS.

## Justificación
1. **Eficiencia Financiera y de Red en la Nube (FinOps):** Realizar solo 2 llamadas HTTP a IDE en el alta del viaje y 1 llamada HTTP a OSRM por viaje (cacheada en `trip_route`) reduce a **cero** el tráfico HTTP saliente durante la ingesta continua de pulsos GPS.
2. **Simplicidad Operativa sin Sobrecarga de RAM:** El cálculo geométrico punto-segmento en Java 21 tiene complejidad $O(N)$ sobre los vértices de la polilínea (microsegundos de CPU) y no requiere motores externos.
3. **Idempotencia yTolerancia a Fallos:** La clave `ROUTE_DEVIATION:TRIP:{tripId}` garantiza junto al índice único `uq_inspection_case_dedup_key` que múltiples posiciones fuera de ruta en un mismo viaje generen un solo expediente de fiscalización, y el modo degradado preserva la disponibilidad del componente central ante caídas de servicios externos.

## Alternativas Descartadas
* **GeoServer + PostGIS en contenedor propio:**
  * *Motivo de descarte:* Levantar GeoServer y extensiones espaciales únicamente para calcular el *buffer* de intersección punto-ruta sumaría entre 1,5 GB y 2,5 GB de RAM base en Antel Elastic Cloud (+12 a 20 *cloudlets*), encareciendo el costo fijo por hora en más de un 60 % sin aportar ruteo vial (que igualmente requiere OSRM).
* **Línea recta entre origen y destino:**
  * *Motivo de descarte:* Las rutas nacionales de Uruguay presentan curvas y trazados que se alejan decenas de kilómetros de la línea geodésica directa entre dos ciudades, lo que produciría falsos positivos constantes.
