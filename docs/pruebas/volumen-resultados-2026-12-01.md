# Prueba de volumen: resultados

- Inicio: 2026-12-02T00:05:26.884309+00:00 · fin: 2026-12-02T00:20:24.749723+00:00
- Objetivos (SLO): lectura p95 ≤ 1000 ms · escritura p95 ≤ 500 ms · errores ≤ 1% · pérdida de datos = 0
- Limitador del cliente: lecturas 5.0/s (4 hilos) · ingesta en rampa 25, 50, 100, 200, 400/s (32 hilos, 15 s por escalón) · eventos 10/s

## 1. Volumen de datos por nivel

| Tabla | 1 bloque(s) | 4 bloque(s) | 10 bloque(s) |
|---|---:|---:|---:|
| `company` | 21 | 81 | 201 |
| `app_user` | 524 | 2.084 | 5.204 |
| `vehicle` | 502 | 2.002 | 5.002 |
| `peripheral_node` | 510 | 2.040 | 5.100 |
| `guide` | 20.000 | 80.000 | 200.000 |
| `trip` | 20.000 | 80.000 | 200.000 |
| `trip_route` | 20.000 | 80.000 | 200.000 |
| `trip_event` | 59.000 | 236.895 | 591.825 |
| `tracking_position` | 500.000 | 2.005.343 | 5.016.192 |
| `weighing` | 10.000 | 40.000 | 100.000 |
| `inspection_case` | 2.000 | 8.000 | 20.000 |
| `audit_log` | 5.000 | 20.000 | 50.000 |
| **Tamaño de la base** | 110,5 MB | 414,4 MB | 1.020,2 MB |
| Tiempo de carga del nivel | 33 s | 105 s | 191 s |

## 2. Tiempos de respuesta de lectura (p95, ms)

| Consulta | 1 bl. | 4 bl. | 10 bl. | Crecimiento | Respuesta (último nivel) | Veredicto |
|---|---:|---:|---:|---:|---:|---|
| GET /monitoring/trips (página al azar, 20 por página) | 166 | 383 | 1.254 | ×7,6 | 8,6 KB | ❌ supera el SLO |
| GET /monitoring/trips con empresa, estado y fechas | 76 | 265 | 630 | ×8,2 | 8,8 KB | ⚠️ crece con los datos |
| GET /monitoring/trips/{id} (guía, eventos, pesajes, última posición) | 25 | 11 | 15 | ×0,6 | 994 B | ✅ |
| GET /inspection-cases?status=DETECTED (sin paginar) | 358 | 620 | 7.607 | ×21,2 | 2,8 MB | ❌ supera el SLO |
| GET /inspection/vehicles?companyId= (CU-21, orden por defecto) | 17 | 9 | 9 | ×0,5 | — | ❌ errores 100% |
| GET /inspection/vehicles?sort=status:asc (CU-21, todas las empresas) | 25 | 38 | 80 | ×3,2 | 1,2 MB | ✅ |
| GET /empresa/viajes (responsable, sin paginar) | 69 | 36 | 37 | ×0,5 | 390,5 KB | ✅ |
| GET /admin/auditoria (bitácora) | 49 | 124 | 447 | ×9,1 | 8,9 MB | ⚠️ crece con los datos |
| GET /public/companies/{rut}/permits (anónimo) | 9 | 7 | 6 | ×0,7 | 40 B | ✅ |
| GET /public/statistics?year= (anónimo, agregados) | 107 | 490 | 3.536 | ×33,0 | 763 B | ❌ supera el SLO |

Los datos crecieron ×10,0 entre el primer y el último nivel. "Crece con los datos" marca consultas cuyo p95 aumenta más de la mitad de lo que crecieron los datos: van a necesitar índice, paginación o caché antes que el resto.

## 3. Throughput de escritura: ingesta de tracking

| Nivel | Tasa pedida | Aceptadas/s | Persistidas/s | p95 (ms) | Errores | 429 | ¿Dentro del SLO? |
|---|---:|---:|---:|---:|---:|---:|---|
| 1 bl. | 25 | 24,8 | 24,8 | 35 | 0 | 0 | ✅ |
| 1 bl. | 50 | 49,2 | 49,2 | 35 | 0 | 0 | ✅ |
| 1 bl. | 100 | 96,6 | 96,6 | 53 | 0 | 0 | ✅ |
| 1 bl. | 200 | 182,2 | 130,2 | 1.000 | 0 | 0 | ❌ |
| 4 bl. | 25 | 24,8 | 24,8 | 24 | 0 | 0 | ✅ |
| 4 bl. | 50 | 49,1 | 49,1 | 34 | 0 | 0 | ✅ |
| 4 bl. | 100 | 96,9 | 96,9 | 15 | 0 | 0 | ✅ |
| 4 bl. | 200 | 187,3 | 187,3 | 11 | 0 | 0 | ✅ |
| 4 bl. | 400 | 364,3 | 364,3 | 12 | 0 | 0 | ✅ |
| 10 bl. | 25 | 24,8 | 24,8 | 18 | 0 | 0 | ✅ |
| 10 bl. | 50 | 49,2 | 49,2 | 25 | 0 | 0 | ✅ |
| 10 bl. | 100 | 96,7 | 96,7 | 50 | 0 | 0 | ✅ |
| 10 bl. | 200 | 165,7 | 117,0 | 1.876 | 0 | 0 | ❌ |

| Nivel | Máx. sostenida (aceptadas/s) | Persistidas/s (promedio de toda la rampa) | Drenaje de la cola | Aceptadas | Persistidas | Perdidas | Equivale a camiones (1 posición cada 30 s) |
|---|---:|---:|---:|---:|---:|---:|---:|
| 1 bl. | 96,6 | 77,9 | 6,7 s | 5.343 | 5.343 | ✅ 0 | 2.898 |
| 4 bl. | 364,3 | 140,4 | 0,2 s | 10.849 | 10.849 | ✅ 0 | 10.930 |
| 10 bl. | 96,7 | 77,2 | 5,0 s | 5.366 | 5.366 | ✅ 0 | 2.900 |

La API responde 202 al encolar en JMS; "persistidas" cuenta las filas que ya escribió el MDB. Si las aceptadas superan a las persistidas, la cola crece y el retraso de la fiscalización también.

## 4. Escritura de eventos del chofer (lotes idempotentes)

| Nivel | Lotes/s | Eventos/s | p95 (ms) | Errores | Creados | Guardados | Rechazados | Reenvíos (no duplicados) | Login p95 (ms) |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 bl. | 10,0 | 44,6 | 25 | 0 | 895 | 895 | 0 | 22 (0) | 208 |
| 4 bl. | 10,0 | 46,3 | 18 | 0 | 930 | 930 | 0 | 15 (0) | 219 |
| 10 bl. | 10,0 | 45,3 | 23 | 0 | 910 | 910 | 0 | 19 (0) | 226 |

## 5. Capacidad y estabilidad de la base

| Nivel | Deadlocks | Rollbacks | Esperas por bloqueo (máx.) | Conexiones (máx.) | Consulta más larga | Archivos temporales | Cache hit | Crecimiento del disco | Memoria (pico) |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 1 bl. | 0 | 0 | 0 | 12 | 15 ms | 10 (34,9 MB) | 100,0 % | 1,6 MB | carga-volume-9e312a02-app-1: 12,6 %, carga-volume-9e312a02-db-1: 2,6 % |
| 4 bl. | 0 | 0 | 0 | 12 | 0 ms | 106 (328,4 MB) | 99,7 % | 2,4 MB | carga-volume-9e312a02-app-1: 13,9 %, carga-volume-9e312a02-db-1: 6,0 % |
| 10 bl. | 0 | 0 | 0 | 12 | 3 ms | 390 (1,9 GB) | 99,7 % | 1,6 MB | carga-volume-9e312a02-app-1: 14,3 %, carga-volume-9e312a02-db-1: 12,0 % |

| Nivel | Errores en el log | Timeouts | Pool de conexiones agotado | OutOfMemory | Llamadas a IDE/OSRM |
|---|---:|---:|---:|---:|---:|
| 1 bl. | 82 | 0 | 0 | 0 | 0 |
| 4 bl. | 82 | 0 | 0 | 0 | 0 |
| 10 bl. | 82 | 0 | 0 | 0 | 0 |

## 6. Rate limits

- Respuestas 429 recibidas: **0**. carga.uy no tiene límite de tasa propio: ningún endpoint protege a la base de un cliente que mande más de lo que el MDB y PostgreSQL procesan.
- Intentos de llamar a IDE u OSRM durante la prueba: **0** (el entorno las apunta a una dirección local cerrada; los viajes sintéticos ya tienen ruta guardada).
- El cliente respetó su propio limitador (token bucket) y, ante 429/503, `Retry-After` o backoff exponencial.
