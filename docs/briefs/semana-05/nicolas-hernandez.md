# Brief S5 — Nicolás H — Nube de Antel + autenticación de nodos (CU-14)

## Contexto

Esta semana tenés dos frentes:

- **Nube de Antel, con Juan.** Tu guía (`docs/DEPLOY-NUBE.md`) y tus scripts ya están en `main`.
  - Vos levantás la base y los mocks (AN1).
  - Juan despliega `carga-app` encima (AN3), así que **AN1 va el jueves**.
- **Nodos, de tu decisión** (`docs/decision-nodos.md`).
  - Hacés la base: la migración (N1) y la autenticación del nodo (CU-14).
  - También el reintento del mock de tracking (CU-15b), que conocés bien.
  - Dámaso hace la API de nodos (N2) y la ingesta (CU-15) sobre tu trabajo.
  - **N1 va el miércoles y N3 el viernes.**

Si en la reunión se cambió algo de la decisión (opción A o B, GPS por camión o plataforma), actualizá primero el documento.

## Pendiente de semanas anteriores (primero)

- Nada pendiente.

## Tareas

### AN1 — PostgreSQL y mocks en Antel (M · 2 pts, ⚠️ jueves)
- **Base**, según las secciones 3 y 4 de la guía:
  - PostgreSQL 16, con un usuario propio (`carga_app`) y sin acceso público;
  - migraciones con `scripts/migrate-db.ps1`, hasta la última de `main`;
  - usuarios demo desactivados (`scripts/disable-demo-users.sql`);
  - nada de `scripts/dev/`.
- **Mocks:**
  - `carga-mocks` va en un contenedor **separado** de `carga-app`, para poder simular su caída sin tocar el central;
  - anotá el host interno: Juan lo usa en `BALANZAS_URL`.
- Durante la semana, **cada migración que se mergea la aplicás también en Antel**, con el mismo script.
- Cuando cambie `mocks/` (N5 de Mateo, N9, CU-15b), publicá la imagen nueva y actualizala en Antel.
- Secretos nuevos y solo en el panel. Completá en la guía los ⏳ de la base y de los mocks.
- **Terminado:**
  - Juan puede apuntar `carga-app` a la base;
  - `GET /balanzas/pesajes` del mock responde desde la red interna;
  - `schema_migrations` tiene todas las migraciones de `main`.

### N1 — Migración y entidad de nodos (S · 1 pt, ⚠️ miércoles)
- Migración `000007` según la sección 4 de la decisión:
  - `credential_hash`, `base_url`, `last_seen_at`, etc.;
  - nombre único.
- Los campos nuevos en `PeripheralNode`.
- **Terminado:** mergeada y aplicada sin errores sobre una base nueva; avisar en el grupo.

### N3 — CU-14: autenticación del nodo (M · 2 pts, ⚠️ viernes)
- **Credencial** `<id>.<secreto>`: se genera con `SecureRandom` y se guarda solo el hash. Dámaso la usa en el alta y la regeneración (N2).
- **`@NodeAuthenticated(NodeType)` y `NodeAuthenticationFilter`:**
  - el filtro deja un `NodePrincipal` en el `SecurityContext`;
  - actualiza `last_seen_at`;
  - `AuthenticationFilter` (JWT) saltea esos endpoints.
- **Errores**, según la sección 3.3:
  - `MISSING_NODE_CREDENTIAL`;
  - `INVALID_NODE_CREDENTIAL`;
  - `NODE_DISABLED`;
  - 403 si el tipo de nodo no corresponde.
- **Contrato:**
  - sección de autenticación en `docs/api/nodos-perifericos.md`;
  - en `docs/decision-nodos.md`, las preguntas de la sección 7 marcadas con lo que se decidió.
- **Terminado:**
  - hay tests de cada error y del caso bueno;
  - Dámaso puede usar la anotación en CU-15.

### CU-15b — Reintento en el nodo (M · 2 pts, sábado)
- Es el flujo alternativo 2 del CU, en `mocks/tracking.py`:
  - si el central no responde (caído, *timeout* o 5xx), las posiciones quedan en una cola local;
  - cuando el central vuelve, se reenvían en orden.
- La cola tiene un tope (por ejemplo, 1000 posiciones), y el log muestra cuántas quedan pendientes.
- Coordiná con Mateo, que en N5 cambia el mismo archivo para la credencial.
- **Terminado:** con `carga-app` detenido unos minutos, al levantarlo llegan todas las posiciones de ese período, sin duplicados.

## Ramas sugeridas
`chore/antel-base-mocks` · `feature/nodos-migracion` · `feature/cu14-auth-nodo` · `feature/mock-tracking-reintento`
