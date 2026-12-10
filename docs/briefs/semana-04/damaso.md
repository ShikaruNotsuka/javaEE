# Brief S4 — Dámaso — Integración con las balanzas

## Contexto

La fiscalización necesita datos reales de los nodos. Esta semana el componente central **consulta las balanzas y guarda los pesajes** (CU-07), con **modo degradado** si la balanza no responde. Sobre esos pesajes trabajan las detecciones de Nicolás C (CU-08 y CU-10). Ya conocés el tema: escribiste el ADR de mensajería y el contrato de nodos.

Tareas **prioritarias para el sábado**; como máximo, el domingo a la noche.

## Pendiente de semanas anteriores

- **Contrato de nodos:** en `docs/api/nodos-perifericos.md`, la ruta de tracking aparece sin el prefijo `/carga-uy`.

## Tareas

### CU-07 — Consultar pesajes de las balanzas (⚠️ sábado)
- Cliente en el central que consulta `GET /balanzas/pesajes?licensePlate=&date=` del mock (URL por variable de entorno; en la nube apunta a A4 de Nicolás H).
- Guardar cada pesaje en `weighing` (nodo, vehículo, viaje si corresponde, peaje, peso y fecha), sin duplicar si se consulta dos veces.
- **Modo degradado:** si la balanza responde 503 o supera el *timeout*, el flujo del viaje sigue, la falla queda registrada en el log y se reintenta después. Esto lo pide la letra y va al video de la entrega.
- Definir y documentar **cuándo se consulta** (por ejemplo, al iniciar o terminar un viaje, o con una tarea periódica) y avisarle a Nicolás C, que dispara CU-08 y CU-10 a partir del pesaje guardado.
- **Terminado:**
  - con el mock arriba, los pesajes quedan en `weighing`;
  - con la caída simulada (`/control/toggle-outage`), el sistema sigue funcionando;
  - tests del cliente con éxito, 503 y *timeout*.

### Base de la ingesta de tracking para CU-15 (si da el tiempo)
- Preparar el consumidor JMS para que guarde en `tracking_position` y sea idempotente ante mensajes repetidos.
- La autenticación del nodo depende de la decisión R2 (Nicolás H), así que el endpoint definitivo queda para la semana 5.

## Ramas sugeridas
`feature/balanzas` · `feature/tracking-ingesta`
