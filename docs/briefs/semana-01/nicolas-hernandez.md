# Brief S1 — Nicolás Hernández — Backend

## Contexto

El login actual guarda el usuario en la `HttpSession` de WildFly. Eso no sirve para la app móvil y va contra el requisito de escalar horizontalmente sin estado local en el servidor. Tu primera tarea es pasar a **token**, que destraba a web y móvil. Después, la API de la empresa (vehículos, guías, viajes) con **autorización en la capa de servicios**, como pide la letra.

## Tareas

### B1 — Autenticación por token, sin estado (L · 3 pts) — ⚠️ prioridad día 1
- **Qué:**
  - `POST /api/auth/login` devuelve un token firmado (JWT, con usuario, roles, empresa y expiración). La clave de firma va en `.env`/variable de entorno, **nunca en el repo**.
  - Filtro JAX-RS (`ContainerRequestFilter`) que valida `Authorization: Bearer ...` y expone el usuario y sus roles (`SecurityContext`).
  - Los EJBs validan rol y empresa (por ejemplo, un `RESPONSIBLE` solo ve datos de su empresa).
- **Día 1:** publicar en el grupo el formato de request/response del login y del token (lo usan Lucas, Nicolás C y Juan).
- **Terminado:** login web y móvil funcionan con token; un endpoint protegido responde 401 sin token y 403 con el rol equivocado. Tests del filtro.

### B2 — API de vehículos (M · 2 pts)
- **Qué:** `VehicleService` (EJB) + `GET/POST/PUT/DELETE /api/empresa/vehiculos`. Solo `RESPONSIBLE`, solo vehículos de su empresa. Validar fechas de permiso y matrícula única.
- **Depende de:** D1 (Mateo).
- **Terminado:** CRUD probado (Postman o test) y usado por la pantalla de Lucas (W3).

### B3 — API de guías y viajes (M · 2 pts)
- **Qué:** `POST /api/empresa/viajes` crea la guía y el viaje asignado (vehículo + chofer de la misma empresa, estado `ASSIGNED`) en **una transacción**. `GET /api/empresa/viajes` lista los viajes con estado.
- **Depende de:** D1, D2.
- **Terminado:** rechaza vehículo o chofer de otra empresa (403/400); lo usan W1 y W4.

## Archivos que vas a tocar
`carga-common` (interfaces y DTOs), `carga-ejb/.../ejb/`, `carga-web/.../web/`

## Ramas sugeridas
`feature/auth-token` · `feature/api-vehiculos` · `feature/api-viajes`

## Fuera de alcance
Usuario gub.uy (semana 2: el token de B1 se emitirá también después del login con gub.uy).
