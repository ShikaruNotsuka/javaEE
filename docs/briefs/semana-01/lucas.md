# Brief S1 — Lucas — Web + Base de datos

## Contexto

Hoy el front es una sola página de login (`index.html` + `auth.js`). Esta semana lo convertís en el **frontoffice de la empresa**: estructura común, ABM de vehículos y listado de viajes. Es la cara visible del prototipo.

## Tareas

### W2 — Estructura del front autenticado (M · 2 pts) — prioridad día 1-2
- **Qué:** en `carga-web/src/main/webapp/`:
  - `assets/js/api.js`: helper `apiFetch()` que agrega el token (B1) y maneja 401 → volver al login.
  - layout común (menú: Vehículos, Viajes, Salir) y "guard" que redirige al login si no hay sesión o el rol no es `RESPONSIBLE`.
- **Depende de:** B1 (Nicolás H). Acordar con él el formato del token el día 1 y adaptar `auth.js`.
- **Terminado:** login → menú; recargar la página mantiene la sesión; sin token redirige al login.

### W3 — ABM de vehículos (L · 3 pts)
- **Qué:** listado + alta + edición + baja de vehículos de la empresa (matrícula, marca, modelo, peso, capacidad, permiso, vencimiento ITV y permiso). Validaciones en el formulario (fechas, números > 0).
- **Depende de:** B2. Mientras tanto, datos de prueba en el front.
- **Terminado:** las cuatro operaciones funcionan contra `/api/empresa/vehiculos` y se reflejan en la tabla `vehicle`.

### W4 — Listado de viajes de la empresa (M · 2 pts)
- **Qué:** tabla de viajes con guía (origen → destino), vehículo, chofer y **estado** (`ASSIGNED` / `IN_PROGRESS` / `FINISHED`). Botón "Nuevo viaje" que lleva a la pantalla de Mateo (W1).
- **Depende de:** B3, D2 (estado del viaje).
- **Terminado:** después de que el chofer sincroniza "inicio de viaje" desde el móvil, el viaje aparece como `IN_PROGRESS` al recargar.

## Archivos que vas a tocar
`carga-web/src/main/webapp/**`

## Ramas sugeridas
`feature/web-layout-auth` · `feature/web-vehiculos` · `feature/web-listado-viajes`

## Fuera de alcance
Perfil de empresa, infracciones, frontoffice público (semanas siguientes).
