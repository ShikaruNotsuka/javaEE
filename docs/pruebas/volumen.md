# Prueba de volumen

Mide cómo se comporta carga.uy cuando las tablas crecen:
- **tiempos de respuesta:** cuánto tarda en consultar, leer o escribir registros;
- **throughput:** cuántas transacciones procesa por segundo bajo carga pesada;
- **capacidad y estabilidad de la base:** timeouts, bloqueos, memoria, disco y pérdida de datos;
- **escalabilidad:** hasta qué volumen aguanta la arquitectura actual antes de necesitar mejoras.

Todo el tráfico respeta límites de tasa (ver la sección 4).

## 1. Cómo se corre

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/test-volume.ps1
```

El script:
1. construye la imagen de `carga-app`;
2. levanta un entorno **descartable** con su propio proyecto de compose (contenedores, red y volumen propios; no toca el stack de desarrollo);
3. corre `tests/volume/volume_test.py`;
4. al terminar, borra el entorno y sus datos.

El resultado queda en `target/carga-volume-<id>/resultados/`:
- `volumen.md`: el informe;
- `volumen.json`: todos los números.

Requiere Docker y Python 3.9 o superior, sin paquetes extra.

Parámetros útiles:

| Parámetro | Por defecto | Para qué |
|---|---|---|
| `-Levels` | `1,4,10` | Bloques de datos acumulados por nivel (ver la sección 2) |
| `-IngestRates` | `25,50,100,200,400` | Escalones de la rampa de ingesta de tracking, en pedidos por segundo |
| `-AppMemory`, `-DbMemory` | sin límite | Limitar la memoria de `carga-app` y de PostgreSQL (por ejemplo `2g`), para parecerse a los nodos de Antel |
| `-KeepRunning` | — | Dejar el entorno levantado para mirarlo después |
| `-RunnerArgs` | — | Opciones del runner en un texto, por ejemplo `'--read-rate 10 --slo-read-p95-ms 800'` (`python tests/volume/volume_test.py --help`) |

Una corrida completa con los valores por defecto tarda entre 25 y 40 minutos y ocupa unos 6 GB de disco en Docker mientras dura.

## 2. Datos

`tests/volume/seed-volume.sql` genera datos sintéticos en **bloques**, con IDs en rangos reservados. Así la base crece entre niveles sin borrar lo anterior. Un bloque tiene:

| Tabla | Por bloque | Detalle |
|---|---:|---|
| `company` | 20 | Cada una con su responsable |
| `vehicle` y `peripheral_node` | 500 + 510 | Un nodo GPS por camión, con credencial, y 10 balanzas |
| `app_user` | 520 | 500 choferes y 20 responsables |
| `guide`, `trip` y `trip_route` | 20.000 | 40 viajes por vehículo: 39 terminados y 1 en curso, con la ruta ya calculada |
| `trip_event` | 58.500 | Inicio, incidente y fin |
| `tracking_position` | 500.000 | 1.000 por vehículo |
| `weighing` | 10.000 | 20 por vehículo |
| `inspection_case` | 1.950 | Uno cada 10 viajes, con estados variados |
| `audit_log` | 5.000 | 10 por vehículo |

Con `-Levels 1,4,10`, la base pasa por 1, 4 y 10 bloques. El último nivel tiene 200 empresas, 5.000 camiones, 200.000 viajes y 5 millones de posiciones.

Los datos solo sirven en entornos descartables: los usuarios sintéticos tienen la contraseña pública `Demo1234`.

## 3. Qué se mide en cada nivel

| Aspecto | Cómo | Objetivo (configurable) |
|---|---|---|
| **Tiempo de respuesta de lectura** | 40 pedidos a 5 por segundo a cada consulta que recorre tablas grandes: monitoreo (lista, filtros y detalle), casos de fiscalización, vehículos a fiscalizar, viajes de la empresa, auditoría, permisos y estadísticas públicas. Se informan p50, p95, p99 y el tamaño de la respuesta | p95 ≤ 1.000 ms |
| **Throughput de ingesta** | Rampa de tasas sobre `POST /nodos/tracking/posiciones` con 2.000 camiones distintos. Mide las aceptadas por segundo (202, encoladas en JMS) y las persistidas por segundo (filas que escribe el MDB). Corta en el primer escalón que no cumple el objetivo: ese es el **punto de quiebre** | p95 ≤ 500 ms, errores ≤ 1 %, ≥ 90 % de la tasa pedida y persistencia ≥ 90 % de lo aceptado |
| **Escritura transaccional** | Lotes de 5 eventos del chofer (`POST /chofer/eventos`) a 10 lotes por segundo, con 10 % de reenvíos. Verifica en la base que cada evento creado esté guardado una sola vez | Sin pérdidas ni duplicados |
| **Pérdida de datos** | Compara lo aceptado por la API con lo que quedó en la base, después de esperar que se drene la cola JMS | 0 |
| **Estabilidad de la base** | Cada 3 s durante la escritura: esperas por bloqueos (`pg_locks`), conexiones, consulta activa más larga, memoria y CPU de los contenedores. Antes y después: deadlocks, rollbacks, archivos temporales, *cache hit* y crecimiento del disco | 0 deadlocks y 0 errores de pool |
| **Log de WildFly** | Cuenta errores, timeouts de transacción, pool de conexiones agotado, `OutOfMemoryError` y llamadas a IDE u OSRM | 0 |
| **Escalabilidad** | Compara el p95 de cada consulta entre el primer y el último nivel contra lo que crecieron los datos, y el punto de quiebre de la ingesta en cada nivel. La capacidad se expresa en camiones reportando una posición cada 30 segundos | — |

Las latencias se miden desde el momento en que el pedido **tenía** que salir, no desde que salió. Así, si el sistema se satura y los pedidos esperan, esa espera también cuenta y no se esconde.

## 4. Rate limits

- **APIs externas.** Cada posición de tracking evalúa el desvío de ruta (CU-18c). Si el viaje no tiene ruta guardada, eso llama a IDE (geocodificación) y a OSRM (ruteo). El servidor público de OSRM admite del orden de 1 pedido por segundo, así que una prueba de volumen contra las APIs reales las saturaría y nos bloquearían. Por eso:
  - los viajes sintéticos ya tienen coordenadas y ruta guardada en `trip_route`;
  - el entorno apunta `ROUTING_URL`, `IDE_GEOCODE_URL` y `BALANZAS_URL` a una dirección local cerrada (`127.0.0.1:9`);
  - el informe cuenta los intentos de llamada (líneas "Modo degradado IDE/OSRM" del log), que deberían ser 0.
- **Cliente de la prueba.** Cada escenario pasa por un limitador *token bucket*, a una tasa fija y con hilos acotados, así la prueba nunca manda más de lo configurado. Ante un `429` o `503` respeta `Retry-After` o hace backoff exponencial con jitter, y cuenta los 429 en el informe.
- **Servidor.** carga.uy hoy **no tiene límite de tasa propio**. La rampa de ingesta muestra qué pasa sin él: más allá del punto de quiebre, la API sigue aceptando con 202, pero la cola JMS crece más rápido de lo que el MDB persiste.
- **Destino.** El runner se niega a correr contra un host que no sea local, salvo con `--allow-remote`. No hay que correrlo contra Antel en uso: genera millones de filas.

## 5. Resultados del 01/12/2026

Corrida sobre `main` en `489dc75` (#113), en una PC de desarrollo con Docker Desktop y sin límites de memoria. Las tablas completas están en [`volumen-resultados-2026-12-01.md`](volumen-resultados-2026-12-01.md).

### 5.1 Volumen alcanzado

| Nivel | Empresas | Camiones | Viajes | Posiciones GPS | Base |
|---|---:|---:|---:|---:|---:|
| 1 bloque | 20 | 500 | 20.000 | 500.000 | 110 MB |
| 4 bloques | 80 | 2.000 | 80.000 | 2.000.000 | 414 MB |
| 10 bloques | 200 | 5.000 | 200.000 | 5.000.000 | 1,0 GB |

### 5.2 Tiempos de respuesta (p95)

| Consulta | 1 bl. | 4 bl. | 10 bl. | Diagnóstico |
|---|---:|---:|---:|---|
| Estadísticas públicas (CU-24) | 107 ms | 490 ms | **3.536 ms** | ❌ Crece más rápido que los datos (×33 con ×10 datos): recalcula los agregados de todos los viajes en cada pedido y ordena en disco (1,9 GB de archivos temporales en el último nivel). Necesita caché o una tabla de agregados por mes, porque los meses cerrados no cambian |
| Casos de fiscalización (`/inspection-cases`) | 358 ms | 620 ms | **7.607 ms** | ❌ Sin paginar: devuelve todos los casos del estado (2,8 MB). Necesita paginación como monitoreo |
| Monitoreo, lista (CU-22) | 166 ms | 383 ms | **1.254 ms** | ❌ Paginada, pero con `OFFSET`: las páginas lejanas recorren todo lo anterior. Mejora con paginación por clave (*keyset*) o un índice que cubra el orden |
| Monitoreo con filtros | 76 ms | 265 ms | 630 ms | ⚠️ Dentro del SLO, pero crece con los datos |
| Auditoría (`/admin/auditoria`) | 49 ms | 124 ms | 447 ms | ⚠️ Sin paginar: 8,9 MB por respuesta con 50.000 registros |
| Monitoreo, detalle | 25 ms | 11 ms | 15 ms | ✅ Constante: usa índices por viaje |
| Vehículos a fiscalizar (CU-21, `sort=status`) | 25 ms | 38 ms | 80 ms | ✅ Crece, pero lejos del SLO (1,2 MB con 5.000 vehículos) |
| Viajes de la empresa | 69 ms | 36 ms | 37 ms | ✅ Constante: cada empresa tiene la misma cantidad de viajes |
| Permisos públicos (CU-25) | 9 ms | 7 ms | 6 ms | ✅ Constante |

### 5.3 Throughput de escritura

- **Ingesta de tracking.** La API acepta rápido (202), porque solo encola en JMS. El límite está en el MDB, que persiste y fiscaliza cada posición.
  - Hasta **100 posiciones por segundo** se sostuvo en los tres niveles: lo aceptado se persiste al mismo ritmo, con p95 ≤ 53 ms.
  - A 200 por segundo, en dos de los tres niveles el MDB persistió unas 120-130 por segundo y la cola creció. El p95 subió a 1-2 s.
  - En el nivel de 4 bloques aguantó hasta 364 por segundo: el punto de quiebre varía entre corridas, entre 100 y 360 por segundo.
  - El valor conservador, **100 posiciones por segundo**, equivale a unos **2.900 camiones** reportando cada 30 segundos.
  - El tamaño de la base no cambió el punto de quiebre: lo limita el procesamiento por mensaje, no la consulta.
- **Eventos del chofer.** 10 lotes por segundo (unos 45 eventos por segundo) con p95 ≤ 25 ms en todos los niveles. Todos los eventos creados quedaron guardados una vez, y los 56 reenvíos volvieron como duplicados.
- **Login.** p95 de unos 220 ms: es el costo de PBKDF2 con 210.000 iteraciones, y es intencional.

### 5.4 Estabilidad de la base

| Indicador | Resultado |
|---|---|
| Pérdida de datos | ✅ 0: las 21.558 posiciones aceptadas y los 2.735 eventos creados están en la base |
| Deadlocks, rollbacks, esperas por bloqueo | ✅ 0 en los tres niveles |
| Conexiones | ✅ Máximo 12; el pool nunca se agotó |
| Timeouts y `OutOfMemoryError` | ✅ 0 |
| Memoria | ✅ `carga-app` ≤ 14,3 % y PostgreSQL ≤ 12 % de la memoria de Docker |
| Archivos temporales | ⚠️ 1,9 GB en el último nivel: ordenamientos que no entran en `work_mem` (estadísticas y listas sin paginar) |
| Log de WildFly | ⚠️ Cada posición escribe dos líneas INFO, unos 3 KB. A 100 posiciones por segundo son del orden de 25 GB por día |

### 5.5 Rate limits

- **429 recibidos: 0.** carga.uy no tiene límite de tasa. Más allá del punto de quiebre, la API sigue respondiendo 202 y la cola JMS crece.
- **Llamadas a IDE u OSRM: 0.** El entorno las apunta a una dirección cerrada y los viajes ya tienen ruta.
- **Riesgo encontrado en el código.** Si un viaje no tiene ruta guardada y la geocodificación falla, `InspectionDetectionBean` vuelve a llamar a IDE y a OSRM con **cada posición** de ese viaje: no guarda el fallo. Con 100 posiciones por segundo, eso supera por mucho el límite del servidor público de OSRM (del orden de 1 pedido por segundo). Habría que recordar los fallos por un tiempo y limitar la tasa de llamadas externas.

### 5.6 Bug encontrado

`GET /inspection/vehicles` (CU-21) responde **500** con cualquier orden que no sea `status` o `itv`, incluido el orden por defecto. La consulta siempre carga el parámetro `todayStart`, pero solo lo usa en esos dos órdenes, y Hibernate falla (`No parameter named ':todayStart' in query`). Los tests unitarios no lo detectan porque usan un `EntityManager` simulado. Son los 246 errores del log de la corrida.

### 5.7 Conclusiones: hasta dónde aguanta

Con la arquitectura actual y sin cambios, carga.uy aguanta cómodo el volumen de 4 bloques (80 empresas, 2.000 camiones, 2 millones de posiciones) dentro de los objetivos, salvo el bug de CU-21. Al llegar a 10 bloques (200.000 viajes, 5 millones de posiciones), tres consultas superan el segundo de p95. Por orden de impacto, hay que mejorar:

1. **Paginar** `/inspection-cases` y `/admin/auditoria`.
2. **Cachear o preagregar** las estadísticas públicas por mes cerrado.
3. **Paginación por clave** en el monitoreo.
4. **Límite de tasa** en la ingesta de tracking (por nodo, por ejemplo 1 posición por segundo por camión) y **más consumidores del MDB**, o persistencia por lotes, para subir de 100 posiciones por segundo.
5. **Bajar a FINE** el log por posición y recordar los fallos de IDE y OSRM.

La escritura (eventos, idempotencia) y la integridad de los datos no mostraron problemas en ningún nivel.
