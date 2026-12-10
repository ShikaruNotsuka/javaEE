# Brief S6 — Dámaso — Cierre de CU-13 y CU-15, observabilidad y performance

## Estado al miércoles 18/11

- **Hecho:**
  - el #86 está mergeado;
  - el #95 está mergeado:
    - CU-15c: el mock usa `/nodos/tracking/posiciones` con credencial y se retiró `/tracking-spike`;
    - N2t: los tests de la API de nodos;
    - `mocks/load_test_tracking.py`.
- **Falta de O1:**
  - los logs en JSON;
  - las métricas;
  - la traza de punta a punta;
  - el ADR.
- **Falta de P1:**
  - correr la prueba contra el listado de casos y el monitoreo;
  - el informe `docs/performance.md` con los números.
- **Ojo:** el #95 dejó en conflicto el #92 de Nicolás H (`mocks/tracking.py`). Ayudalo si hace falta.

## Contexto

La semana pasada dejaste la ingesta de tracking (#83), la API de nodos y las balanzas por `base_url`. En el monitoreo del 16/11 el profesor le dio 2/3 a CU-13 y 1/3 a CU-15, y pidió terminarlos. Esta semana tenés tres cosas:
- **cerrar CU-13 y CU-15** con la autenticación del nodo de Nicolás H (N3, miércoles);
- **la observabilidad**, que pide la entrega;
- **la prueba de performance**, que también pide la entrega.

## Pendiente de semanas anteriores (primero)

- **Revisar el #86**, que corrige lo que encontramos en el #83:
  - el endpoint de ingesta queda solo para el administrador hasta N3;
  - el id del nodo ya no sale del usuario;
  - el DTO ignora los campos que manda el mock;
  - se saca la llamada al `.cli` que no existe.

  Si está bien, avisale a Juan para que lo mergee.

## Tareas

### CU-15c — Ingesta autenticada como nodo (M · 2 pts, jueves)
- Cuando entre N3:
  - `TrackingIngestionResource` usa `@NodeAuthenticated(TRACKING)` en lugar de `@RolesAllowed(ADMINISTRATOR)`;
  - el id del nodo sale del `NodePrincipal`, no del cuerpo.
- Retirar `/tracking-spike` y su productor de prueba, y que el mock apunte al endpoint nuevo (coordinar con Mateo, N5).
- **Terminado:**
  - el mock manda posiciones con su credencial y quedan guardadas;
  - un nodo desactivado recibe 401;
  - un nodo de balanza recibe 403.

### N2t — Tests de la API de nodos (S · 1 pt, jueves)
- Tests de `NodeManagementBean`:
  - alta;
  - modificación;
  - activar y desactivar;
  - regenerar la credencial (solo se guarda el hash);
  - la auditoría.
- **Terminado:** cada camino tiene un test y pasan en `mvn verify`.

### O1 — Observabilidad (M · 2 pts, viernes)
- **Logs estructurados:** JSON, con el `correlationId` que ya existe (`docs/correlation-id.md`).
- **Métricas:** MicroProfile Metrics de WildFly, o un endpoint de métricas, con:
  - posiciones ingeridas;
  - pesajes guardados;
  - casos detectados;
  - errores de las balanzas.
- **Trazado:** seguir de punta a punta un flujo, la posición que entra, pasa por la cola y termina en un caso, con el mismo `correlationId` en todos los logs.
- **Terminado:**
  - se puede mostrar una traza completa en la demo;
  - las métricas responden en Antel;
  - el ADR de observabilidad está escrito.

### P1 — Prueba de performance (M · 2 pts, sábado)
- Con k6, JMeter o Gatling contra Docker local, y si se puede, contra Antel:
  - la ingesta de posiciones;
  - el listado de casos;
  - el monitoreo.
- Antes, revisar que `evaluateAllPending` filtre en el JPQL y no en Java.
- Informe en `docs/performance.md`, con el escenario, los resultados (p95, errores, throughput) y los cuellos de botella encontrados.
- **Terminado:** el informe está en `main`, con los números.

## Ramas sugeridas
`feature/cu15-ingesta-nodo` · `test/nodos-api` · `feature/observabilidad` · `test/performance`
