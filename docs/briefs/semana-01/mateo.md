# Brief S1 — Mateo — Web + Base de datos

## Contexto

Tus entidades son lo que destraba al backend esta semana: Nicolás H y Dámaso no pueden hacer los servicios sin ellas. Por eso **D1 va primero**. Después cerrás la pantalla clave del flujo: crear la guía y asignar el viaje.

## Tareas

### D1 — Entidades JPA del flujo de viajes (L · 3 pts) — ⚠️ prioridad día 1-2
- **Qué:** en `carga-ejb/src/main/java/uy/cargauy/entity/`, mapear las tablas existentes: `Company`, `CompanyMembership`, `Vehicle`, `Guide`, `Trip`, `TripEvent` (+ enum `TripEventType`). Seguir el estilo de `AppUser`.
- **Ojo:** `trip_event_type` es un enum de PostgreSQL; usar `@Enumerated(EnumType.STRING)` + `@JdbcType(PostgreSQLEnumJdbcType.class)`. `trip_event.id` es `UUID` y **no** se autogenera en Java (lo manda el móvil).
- **Terminado:** compila, despliega en WildFly sin errores y un test/consulta simple lee un `Vehicle` de Supabase.

### D2 — Migración: estado del viaje + datos de demo (M · 2 pts)
- **Qué:** nueva migración `supabase/migrations/20261015_000002_trip_status_and_seed.sql` (no editar la inicial):
  - enum `trip_status` (`ASSIGNED`, `IN_PROGRESS`, `FINISHED`) y columnas `trip.status`, `trip.updated_at`, `trip.version` (la `version` sirve para la política de conflictos de la semana 2).
  - datos de demo: una empresa, un usuario **RESPONSIBLE** y un usuario **DRIVER** de esa empresa, un vehículo.
- **Terminado:** migración aplicada en Supabase y anunciada en el grupo; D1 actualizada con los campos nuevos.

### W1 — Pantalla "Nueva guía y asignar viaje" (M · 2 pts)
- **Qué:** formulario en `carga-web/src/main/webapp/` con datos de la guía (origen, destino, rubro, volumen, fecha) + selector de vehículo y de chofer de la empresa. Llama a `POST /api/empresa/viajes` (B3).
- **Depende de:** B3 (mientras tanto, usar respuestas de prueba). Reusar la estructura de W2 (Lucas).
- **Terminado:** desde la web se crea un viaje y aparece en la tabla `trip` con estado `ASSIGNED`.

## Archivos que vas a tocar
`carga-ejb/.../entity/*`, `supabase/migrations/`, `carga-web/src/main/webapp/`

## Ramas sugeridas
`feature/jpa-entidades-viaje` · `feature/migracion-trip-status` · `feature/web-nueva-guia`

## Fuera de alcance
Entidades de fiscalización, balanzas y tracking (semana 3).
