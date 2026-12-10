# Brief S6 — Nicolás H — Nube de Antel y autenticación de nodos (CU-14)

## Estado al miércoles 18/11

- **Hecho:**
  - el #87 está mergeado;
  - N3 (CU-14) está mergeado con el #90, adelantado al martes.
- **A resolver:** el #92 (CU-15b) tiene conflictos en `mocks/tracking.py` con lo que mergeó Dámaso en el #95. Actualizá la rama con `main`, conservá los cambios de los dos y volvé a probar el reintento.
- **A confirmar en el grupo:** AN1 (base y mocks en Antel), que vencía el martes.

## Contexto

La semana pasada quedaron pendientes tres tareas tuyas, y las tres bloquean a otros:
- **la base y los mocks en Antel (AN1):** sin eso, Juan no puede desplegar `carga-app`;
- **la autenticación del nodo (N3, CU-14):** sin eso, Dámaso no puede cerrar CU-15 ni Mateo el mock con credencial;
- **el reintento del mock de tracking (CU-15b).**

Keycloak en Antel (KC-AN) lo levanta Juan, para que te concentres en esto. El profesor le dio 2/3 a CU-14 y 1/3 a CU-15, así que N3 y CU-15b son las que más pesan. La entrega es el **lunes 23/11**.

## Pendiente de semanas anteriores (primero)

- **Revisar el #87** (cédula de gub.uy) y aprobarlo; el comentario explica qué mirar. Sigue sirviendo con Keycloak, que devuelve el mismo claim.
- **Aplicar en Antel la migración `000009`**, y después cada migración que se mergee. La próxima es la `000010` de Lucas (descargo).

## Tareas

### AN1 — PostgreSQL y mocks en Antel (M · 2 pts, ⚠️ martes)
- Lo que se describe en las secciones 3 y 4 de `docs/DEPLOY-NUBE.md`:
  - una base sin acceso público, con el usuario `carga_app`;
  - todas las migraciones aplicadas con `scripts/migrate-db.ps1`;
  - usuarios demo desactivados.
- `carga-mocks` en un contenedor aparte.
- Pasarle a Juan el host interno de la base y el de los mocks.
- **Terminado:**
  - `schema_migrations` tiene todas las migraciones de `main`;
  - `GET /balanzas/pesajes` responde desde la red interna;
  - en la guía no queda ningún ⏳ de la base ni de los mocks.

### N3 — CU-14: autenticación del nodo (M · 2 pts, ⚠️ miércoles)
- Lo que describía el brief de la semana 5:
  - credencial `<id>.<secreto>`, de la que solo se guarda el hash (ya la genera `NodeManagementBean`);
  - `@NodeAuthenticated(NodeType)` y `NodeAuthenticationFilter`, que actualiza `last_seen_at`;
  - `AuthenticationFilter` saltea esos endpoints;
  - errores `MISSING_NODE_CREDENTIAL`, `INVALID_NODE_CREDENTIAL` y `NODE_DISABLED`, y 403 si el tipo de nodo no corresponde.
- Avisar en el grupo apenas esté, porque Dámaso y Mateo arrancan sobre esto.
- **Terminado:**
  - hay tests de cada error y del caso bueno;
  - Dámaso puede poner la anotación en `TrackingIngestionResource`.

### CU-15b — Reintento en el mock de tracking (M · 2 pts, viernes)
- Si el central no responde (caído, *timeout* o 5xx), las posiciones quedan en una cola local con tope, y se reenvían en orden cuando vuelve.
- Coordinar con Mateo, que en N5 toca el mismo archivo (`mocks/tracking.py`).
- **Terminado:** con `carga-app` detenido unos minutos, al levantarlo llegan todas las posiciones, sin duplicados.

## Además
- Escribir el ADR de la autenticación de nodos en `docs/adr/` y pasárselo a Juan.

## Ramas sugeridas
`chore/antel-base-mocks` · `feature/cu14-auth-nodo` · `feature/mock-tracking-reintento`
