# Brief S2 — Lucas — Web + Base de datos

## Contexto

Tu frontoffice de empresa (vehículos, viajes, modo demo) está muy completo pero quedó en una rama 24 commits atrás de `main` y sin PR. Esta semana lo metés en `main`, lo conectás a las APIs reales de Dámaso, sumás la pantalla de nueva guía de Mateo y agregás el botón **"Ingresar con gub.uy"**.

## Tareas

### W6 — Rama al día y PR (M · 2 pts) — prioridad día 1-2
- Actualizar `feature/web-frontoffice-lucas` con `main` y resolver `assets/js/auth.js`: el login de `main` usa el token de B1 (`docs/auth.md`); tu `api.js` tiene que usar ese token y manejar 401 → login.
- **Terminado:** PR mergeado; el modo demo sigue funcionando; login real con `responsable@demo.carga.uy` / `Demo1234` (datos de `scripts/dev/seed-chofer-demo.sql`).

### W7 — Conectar vehículos y viajes a las APIs reales (M · 2 pts)
- Las pantallas usan `/api/empresa/vehiculos` (B2) y `/api/empresa/viajes` (B3) de Dámaso, según `docs/api/empresa.md` (día 1).
- **Terminado:** alta, edición y baja de vehículos se guardan en la base; el listado muestra el estado real de los viajes (cambia cuando el chofer registra eventos en la app).

### W1 — Nueva guía y asignación (M · 2 pts)
- Integrar `nueva-guia.html` de Mateo (rama `feature/new.guide+entities-sparano`) y conectarla a `POST /api/empresa/viajes` (B3), con el token y los selectores de vehículo y chofer de la empresa.
- **Terminado:** el viaje creado desde la web aparece en la app del chofer.

### G3 — "Ingresar con gub.uy" en la web (S · 1 pt)
- Botón en el login que va a `/carga-uy/api/auth/gubuy/login?client=web`; al volver, guardar el token igual que en el login interno. Según `docs/auth-gubuy.md` (Nicolás H, día 1).
- Si el usuario entra por primera vez y todavía no tiene rol de responsable, mostrar un mensaje claro en lugar del panel.
- **Terminado:** con Docker en el 8080 y un usuario de prueba de ID Uruguay, se entra a la web.

### Si da el tiempo
- Detalle de un viaje con los eventos del chofer (`GET /api/empresa/viajes/{id}/eventos`, B7).

