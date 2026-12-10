# ADR-0006: Observabilidad de punta a punta (Correlation ID, Logs JSON y Métricas)

- **Estado:** Aceptado / En implementación (Semana 6 - O1)
- **Fecha:** 2026-11-21
- **Contexto:** `carga_uy_g1_2026` (Jakarta EE / WildFly, ingesta asincrónica por cola JMS `TrackingQueue`, evaluación de fiscalización, sincronización de balanzas y monitoreo).

## Contexto y problema

El flujo de ingesta y fiscalización atraviesa múltiples etapas (HTTP JAX-RS, cola JMS `TrackingQueue`, `MessageDrivenBean` / EJB y tareas programadas o consultas a balanzas). Sin un identificador compartido ni métricas centralizadas, resulta difícil correlacionar un evento de tracking desde la ingesta hasta su persistencia/evaluación, filtrar logs de forma estructurada y cuantificar el volumen o los fallos de las integraciones externas sin depender de herramientas pesadas adicionales.

## Decisiones

### 1. Propagación de `X-Correlation-ID`
- Se resuelve o genera un `X-Correlation-ID` (`CorrelationId.resolve(...)`) y se almacena en el contexto del hilo (`CorrelationId.set(...)`), limpiándose siempre en bloques `finally` (`CorrelationId.clear()`) para evitar fugas entre hilos reutilizados por el contenedor.
- En `TrackingIngestionResource`, el identificador se adjunta como propiedad JMS (`CorrelationId.HEADER`) en el `TextMessage` enviado a `java:/jms/queue/TrackingQueue` y se registra en los logs (`cid=<id>`).
- En `TrackingConsumerMdb`, se extrae la propiedad `CorrelationId.HEADER` del mensaje JMS entrante, se restaura en el hilo de ejecución al iniciar `onMessage` y se limpia en `finally`, manteniendo la trazabilidad end-to-end y en los mensajes de error.

### 2. Logs estructurados en JSON en WildFly
- Se configura un `json-formatter` (`name="json"`, con salida formateada de excepciones y detalles) en el subsistema de logging de WildFly y se asocia al `console-handler` (`CONSOLE`) mediante CLI idempotente (`wildfly/docker-configure-datasource.cli`) durante la preparación del servidor.
- Los mensajes incluyen el marcador `cid=<id>` para facilitar búsquedas rápidas y parseo estructurado (`grep` / `jq` / colectores de logs).

### 3. Métricas de negocio y operación (`ObservabilityMetricsBean` + `MetricsResource`)
- Se define un bean CDI `@ApplicationScoped` (`ObservabilityMetricsBean`, habilitado en `carga-ejb` vía `META-INF/beans.xml` con `bean-discovery-mode="annotated"`) respaldado por contadores thread-safe `AtomicLong`:
  - `posiciones_ingeridas`: posiciones persistidas efectivamente en `TrackingConsumerMdb`.
  - `pesajes_guardados`: registros de pesaje persistidos en `WeighingBean`.
  - `casos_detectados`: nuevos casos de fiscalización creados en `InspectionCaseBean.createOrGetCase(...)` (excluyendo duplicados ya existentes por `dedupKey`).
  - `errores_balanzas`: fallos HTTP (`503`, `401`, respuestas inesperadas) o excepciones/timeouts al consultar balanzas en `ScaleClientBean`.
- Se expone el estado actual mediante el endpoint REST `GET /api/observability/metrics` (`MetricsResource`), devolviendo un snapshot JSON de los contadores.

## Consecuencias

### Positivas
- Trazabilidad continua entre la recepción HTTP de posiciones y su consumo asincrónico en JMS.
- Logs uniformes en formato JSON listos para consulta y agregación.
- Visibilidad inmediata del estado de contadores en tiempo de ejecución sin introducir dependencias externas complejas.
- El acceso null-safe a `ObservabilityMetricsBean` permite que los tests unitarios que instancian beans sin contenedor CDI sigan funcionando sin `NullPointerException`.

### Trade-offs y limitaciones
- Los contadores en memoria (`AtomicLong`) se reinician si se reinicia la instancia de WildFly o el contenedor.
- La precisión de `casos_detectados` y `errores_balanzas` depende de mantener invocados los incrementos en todos los caminos de creación o fallo y de limpiar los `finally` en todo el ciclo de vida de cada petición o mensaje.
