# Brief S2 — Dámaso — Backend (APIs de la empresa)

## Contexto

Tu API del chofer ya está en `main` y la app la usa. Esta semana sos el dueño de las **APIs de la empresa**: con ellas el responsable da de alta vehículos y crea y asigna viajes desde la web, y ese viaje es el que después ve el chofer en la app (que consume tu API). Lucas conecta el front a tus endpoints, así que el contrato va el **día 1**. El tracking y las balanzas pasan a la semana 3.

## Tareas

### C — Contrato `docs/api/empresa.md` (incluido en B2/B3) — ⚠️ día 1
- Endpoints, JSON de ejemplo y errores de B2, B3 y B7, con el mismo estilo que `docs/api/chofer.md` (campos en inglés, igual que la base). Avisar en el grupo cuando esté.

### B2 — API de vehículos (M · 2 pts)
- `GET/POST/PUT/DELETE /api/empresa/vehiculos` con `@RolesAllowed(Roles.RESPONSIBLE)`. La empresa sale del token (`companyId`), nunca del request.
- **EJB:** valida también la empresa (la letra pide autorización en la capa de servicios). Matrícula única, peso y capacidad > 0, fechas de permiso coherentes (CU-02 y sus flujos alternativos).
- **Terminado:** CRUD contra Docker; un responsable no ve ni modifica vehículos de otra empresa; tests del EJB.

### B3 — Guías y asignación de viajes (L · 3 pts)
- `POST /api/empresa/viajes` crea la guía y el viaje asignado en **una transacción**; `GET /api/empresa/viajes` lista los viajes de la empresa con su estado (calculado a partir de los eventos, igual que en `ChoferBean`).
- **Validaciones (CU-04):** vehículo de la empresa con **permiso e ITV vigentes** a la fecha de la guía; chofer de la empresa con rol `DRIVER`; vehículo y chofer **sin otro viaje** en la misma fecha; volumen ≤ capacidad del vehículo.
- **Terminado:** el viaje creado aparece en `GET /api/chofer/viaje-asignado` y en la app; cada validación con su error y su test.
- **Ojo:** Mateo unifica las entidades (D1', aditivo). Arrancá con las de `main`; si D1' no entró para el miércoles, agregá solo lo que necesites.

### B7 — Eventos de un viaje para la web (S · 1 pt)
- `GET /api/empresa/viajes/{id}/eventos`: los eventos que registró el chofer, solo si el viaje es de la empresa del responsable.

### B9 — Decisión de mensajería (S · 1 pt)
- Decidir entre **JMS en WildFly** (tu spike, necesita `standalone-full`) y **RabbitMQ** (ya está en el compose), justificando la distribución de mensajes y la política de entrega (lo pide la letra). Es la base de B10 en la semana 3.
- **Entregable:** ADR en `docs/adr/` (contexto, decisión, alternativas descartadas, consecuencias). Si cambia el `Dockerfile` o el compose, PR chico aparte.

## Pasa a la semana 3
- **B10** tracking de punta a punta y **B11** balanzas con modo degradado: serán lo primero de la semana 3.

## Ramas sugeridas
`feature/api-vehiculos` · `feature/api-viajes` · `chore/mensajeria`
