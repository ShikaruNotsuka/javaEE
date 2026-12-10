# Brief S6 — Nicolás C — Desvío de ruta y casos de prueba de la fiscalización automática

## Estado al miércoles 18/11

- **Pendiente:**
  - CU-18c, que vence el jueves;
  - FT, que vence el viernes.

  Todavía no hay ramas.
- **Sigue pendiente:** cerrar el #76.
- **Para FT:** CU-07 ya guarda los pesajes y dispara la detección (el #88 y el #91), así que los casos de CU-07 y CU-08 ya se pueden escribir.

## Contexto

En el monitoreo del 16/11 el profesor pidió dejar los opcionales y terminar al 100 % los CU. Te tocan dos cosas:
- **El desvío de ruta (CU-18c),** para cerrar CU-18. El umbral de desvío ya se puede cambiar, pero ninguna regla lo usa. El cálculo es con calles reales: direcciones de IDE y rutas de OSRM.
- **Los casos de prueba funcionales de CU-07 a CU-10,** que pidió el profesor, más los del desvío. Lucas completa CU-07 (CU-07c) y te pasa lo que cierre.

Además, Lucas hace el descargo y toca tu `InspectionCaseBean` de CU-23: te va a avisar antes. Keycloak (CU-01) pasó a Juan.

## Pendiente de semanas anteriores (primero)

- **Cerrar el #76** (emulador de gub.uy): queda obsoleto con Keycloak.

## Tareas

### CU-18c — Detección de desvío de ruta (L · 3 pts, ⚠️ jueves)
Hoy el administrador puede cambiar `ROUTE_DEVIATION_TOLERANCE_KM` (CU-18), pero **ninguna regla la usa**, y por eso CU-18 quedó en 2/3. El cálculo tiene que seguir las calles y rutas reales, no una línea recta.

- **Origen y destino con coordenadas (IDE):**
  - al crear la guía, el central geocodifica `origin` y `destination` con la API de direcciones de IDE (`https://direcciones.ide.uy/api/v1/geocode/direcUnica?q=`, con `candidates?soloLocalidad=true` como alternativa);
  - guarda la latitud y la longitud del origen y del destino en `guide`;
  - ojo: IDE solo geocodifica. Sus servicios de ruta (`rutakm`, `tramosCalle`) devuelven coordenadas vacías o error 500.
- **La ruta real (OSRM):**
  - una sola vez por viaje (al iniciarlo, o en la primera posición), se pide la ruta a OSRM: `/route/v1/driving/{lng,lat};{lng,lat}?overview=simplified&geometries=geojson`;
  - se guarda la polilínea (GeoJSON) y la distancia en una tabla `trip_route`;
  - la URL de OSRM sale de una variable de entorno (`ROUTING_URL`). En desarrollo, el servidor público (`router.project-osrm.org`).
- **La regla `ROUTE_DEVIATION`** en `InspectionDetectionBean`:
  - por cada posición de tracking de un viaje en curso, se calcula la distancia mínima de la posición a cada segmento de la polilínea;
  - si supera `ROUTE_DEVIATION_TOLERANCE_KM`, leído vigente en cada evaluación (sin redesplegar), se crea un caso con la evidencia: la posición, la distancia y el umbral aplicado;
  - un caso por viaje: `dedupKey` `ROUTE_DEVIATION:TRIP:<id>`.
- **Modo degradado:** si IDE no encuentra la dirección o OSRM no responde, la guía y el viaje siguen funcionando, la regla se saltea para ese viaje y queda un aviso en el log.
- **Migración:** la `000011`, con las coordenadas de `guide` y la tabla `trip_route`. La `000010` es de Lucas.
- **Datos de prueba:** en el mock de tracking (`mocks/tracking.py`), un viaje que se sale de la ruta (por ejemplo, de la Ruta 1 hacia Nueva Helvecia). Avisales a Mateo y a Nicolás H, que tocan ese archivo.
- **Terminado:**
  - con el umbral en 20 km, el viaje desviado no genera caso;
  - el administrador lo baja a 5 km y, sin redesplegar, la siguiente posición genera el caso de desvío;
  - con OSRM caído, la ingesta sigue y queda el aviso;
  - hay tests de la distancia a la polilínea y de la regla;
  - el caso está en los casos de prueba (FT).

### FT — Casos de prueba funcionales de CU-07 a CU-10 (L · 3 pts, viernes)
- **Documento** `docs/pruebas/fiscalizacion-automatica.md`, con cada caso escrito así:
  - el id;
  - la precondición, con los datos;
  - los pasos;
  - el resultado esperado;
  - el resultado obtenido.
- **Caminos mínimos:**
  - **CU-07:** pesaje correcto, balanza caída y pesaje duplicado;
  - **CU-08:** por debajo del umbral, justo en el umbral, por encima, y después de que el administrador cambia el umbral (CU-18);
  - **CU-09:** permiso vigente, permiso vencido e ITV vencida;
  - **CU-10:** viaje con guía y movimiento sin viaje declarado;
  - **desvío de ruta (CU-18c):** dentro del umbral, fuera del umbral y después de que el administrador cambia el umbral.
- **Automatización:** los mismos casos como tests de integración en `carga-web/src/test`, junto a `InspectionDetectionBeanTest`, con los datos de `seed-fiscalizacion.sql`.
- **Terminado:**
  - el documento tiene todos los casos con su resultado;
  - los tests pasan en `mvn verify`;
  - queda listo para sumarlo al documento de arquitectura cuando se actualice.

## Además
- Escribir el ADR del desvío de ruta en `docs/adr/` y pasárselo a Juan. Tiene que explicar:
  - por qué IDE para las direcciones y OSRM para la ruta;
  - qué pasa si alguno de los dos no responde.

## Ramas sugeridas
`feature/cu18-desvio-ruta` · `test/fiscalizacion-automatica`
