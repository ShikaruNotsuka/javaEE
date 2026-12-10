# Brief S5 — Dámaso — Ingesta de tracking (CU-15) y API de nodos (CU-13)

## Contexto

Ya hiciste la base de la ingesta, CU-07 y las APIs de empresas con auditoría. Esta semana tenés dos tareas:

- **CU-15:** el tracking pasa a ser **definitivo**.
  - El nodo se autentica con su propia credencial (CU-14, de Nicolás H).
  - El central encola la posición por JMS y la guarda sin duplicar.
  - Se retira `/tracking-spike`.
- **CU-13:** la API con la que el administrador gestiona los nodos. Lucas hace la pantalla (N6).

La migración de nodos (N1) llega el **miércoles** y la credencial (N3), el **viernes**. Hasta el viernes, avanzá con el pendiente de CU-07 y con la API de nodos.

## Pendiente de semanas anteriores (primero)

- **CU-07 guarda los pesajes:**
  - `WeighingBean.fetchAndSaveWeighings` no lo llama nadie. Definir cuándo se consulta (al iniciar o terminar un viaje, o con un `@Schedule`) y documentarlo.
  - Cada pesaje guardado dispara `evaluateWeighingAsync` (CU-08 y CU-10), **después del commit**.
  - Sin esto, la balanza no genera ningún caso.
- **Contrato de nodos:** en `docs/api/nodos-perifericos.md`, la ruta de tracking va con el prefijo `/carga-uy`.
WeighingBean.fetchAndSaveWeighings

    Implementación automática: En WeighingBean.java ya se encuentra implementada la tarea programada con @Schedule(minute = "*/5", hour = "*", persistent = false) en el método scheduledFetchAndSaveWeighings(). Este método recorre de forma automática todas las balanzas (SCALE) activas registradas en la base de datos usando sus URLs dinámicas (base_url) cada 5 minutos, ingiriendo los pesajes y disparando el evento post-commit para la evaluación automática (CU-08).

    Uso manual/por evento: El método fetchAndSaveWeighings(String licensePlate, LocalDate date) queda disponible para ser invocado explícitamente desde otros servicios de negocio (por ejemplo, al registrar o finalizar un viaje) cuando se requiera una consulta puntual bajo demanda para una matrícula específica.

2. Sobre el contrato de nodos (docs/api/nodos-perifericos.md)

    En la sección 3.1 del archivo docs/api/nodos-perifericos.md, la ruta ya está correctamente documentada con el prefijo institucional: - **Destino:** POST /carga-uy/api/tracking.
## Tareas

### N2 — CU-13: API de nodos (L · 3 pts, viernes)
- `/admin/nodos`:
  - listar y ver;
  - alta (201 con la credencial, por única vez);
  - modificar;
  - activar o desactivar;
  - regenerar la credencial.
- La generación y el hash de la credencial son de N3 (Nicolás H): coordinar con él la clase que la genera.
- Solo `ADMINISTRATOR`, validado también en el EJB.
- Cada cambio va a `audit_log`: `NODE_CREATED`, `NODE_UPDATED`, `NODE_DEACTIVATED`, `NODE_ACTIVATED` y `NODE_CREDENTIAL_ROTATED`.
- **El jueves**, los endpoints en `docs/api/nodos-perifericos.md`, para que Lucas arranque la pantalla.
- **Terminado:** tests del ABM y de que la credencial no vuelve a aparecer en ningún `GET`.

### CU-15a — Endpoint de ingesta definitivo (N4) (L · 3 pts, sábado)
- `POST /nodos/tracking/posiciones` con `@NodeAuthenticated(NodeType.TRACKING)` (N3):
  - el nodo se toma de la credencial, nunca del cuerpo;
  - se validan la estructura y los datos (coordenadas, fecha, matrícula); si no cumplen, 400 con el motivo (flujo alternativo 1 del CU).
- La posición se encola en JMS. `TrackingConsumerMdb`:
  - la guarda en `tracking_position`, asociada al nodo;
  - es idempotente ante el mismo mensaje repetido;
  - dispara `evaluateTrackingPositionAsync` (CU-09 y CU-10).
- Responde `202` con la confirmación de recepción. Se elimina `TrackingProducerResource` (`/tracking-spike`).
- **Terminado:**
  - el mock manda posiciones con su credencial y se guardan;
  - una credencial inválida o un nodo desactivado da `401`;
  - un mensaje repetido no duplica la posición;
  - hay tests.

### N8 — Balanzas por `base_url` (S · 1 pt, sábado)
- El central toma la URL de cada balanza de `peripheral_node.base_url` (N1), en vez de una sola URL por variable de entorno.
- Solo se consultan los nodos `SCALE` activos.
- **Terminado:** dos balanzas registradas se consultan cada una en su URL; una desactivada no se consulta.

## Ramas sugeridas
`fix/cu07-guardar-pesajes` · `feature/cu13-api-nodos` · `feature/cu15-ingesta-nodo` · `feature/balanzas-nodos`
