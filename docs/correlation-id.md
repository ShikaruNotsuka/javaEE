# Identificador de correlación (`X-Correlation-ID`)

Permite seguir una misma operación a través de la app móvil, el componente central y los nodos periféricos (letra: observabilidad y trazado distribuido).

## Cómo funciona

1. **App móvil:** `CorrelationIdInterceptor` agrega un `X-Correlation-ID` (UUID) a cada request.
2. **Componente central:** `CorrelationIdFilter` (`carga-web`, paquete `observability`):
   - toma el ID del request; si falta o no es válido (solo letras, dígitos, `.`, `_`, `-`, hasta 64 caracteres), genera uno;
   - lo devuelve en la respuesta con el mismo header;
   - registra una línea por request en el log de WildFly (categoría `uy.cargauy.requests`), incluidos los 401 y 403:
     ```
     cid=b4e8c12a-7f62-4b21-99e1-23847f912b3c GET /chofer/viaje-asignado -> 200 (63 ms)
     ```
3. **Nodos periféricos (pendiente, B10 y B11):** propagar el mismo ID en los mensajes de tracking y en las llamadas a balanzas.

## Cómo leerlo desde el código

Durante un request, cualquier código que corra en el mismo hilo (Resources y EJBs locales) lo obtiene con:

```java
import uy.cargauy.common.CorrelationId;

String id = CorrelationId.current().orElse(null);
```

Para propagarlo:

- **Llamada HTTP a un nodo:** enviar el header `CorrelationId.HEADER` (`X-Correlation-ID`) con ese valor.
- **Mensaje (JMS o RabbitMQ):** guardarlo como propiedad o header del mensaje, y en el consumidor volver a fijarlo con `CorrelationId.set(...)` mientras se procesa (y `CorrelationId.clear()` al terminar), para que sus logs usen el mismo ID.

## Cómo buscar una operación en el log

```bash
docker logs carga-app 2>&1 | grep "cid=<id>"
```
