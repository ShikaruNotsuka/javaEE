# Brief S3 — Nicolás Hernández — Backend (usuarios y roles)

## Contexto

Sos el dueño de la autenticación (B1) y tus APIs de vehículos y viajes ya están en `main`. Esta semana armás la parte del **administrador**: el primer administrador, el alta de funcionarios y la gestión de roles, y que **quitar un rol o desactivar una cuenta corte el acceso en serio**. Hoy el filtro confía en los roles que vienen en el token, que dura 12 horas.

gub.uy queda en pausa por recomendación del profesor.

## Pendiente de semanas anteriores (terminar primero)

- **I1 — Secretos fuera del compose:** `docker-compose.yml` y `.env.example` siguen trayendo un `JWT_SECRET` real como valor por defecto. Sacarlo; sin la variable, el compose avisa con un mensaje claro.
- **B8 — Tests del filtro:** sin token → 401; token inválido → 401; rol incorrecto → 403; `@PermitAll` pasa.
- **Tests de `TripBean`:** ningún test detectó el error 500 del listado de viajes (#29). Cubrir al menos el cálculo del estado y las validaciones de CU-04.

## Tareas

### U0 — Contrato `docs/api/usuarios.md` (incluido en U2) — ⚠️ día 1
- Login del backoffice, endpoints del administrador, formato de errores y qué pasa con una sesión cuando se revoca un rol. Lo usan Mateo (W8), Nicolás C (W12) y Juan (M15, M16 y Q1).

### U1 — Primer administrador (S · 1 pt)
- El primer `ADMINISTRATOR` se crea **sin registro público**: un script en `scripts/dev/` para desarrollo y, para el despliegue, un mecanismo por variables de entorno que solo actúe si todavía no hay ningún administrador.
- **Terminado:** con una base nueva, el administrador entra por el login interno; no existe forma de darse el rol desde la API.

### U2 — API del administrador (L · 3 pts)
- `@RolesAllowed(Roles.ADMINISTRATOR)`, con la validación también en el EJB.
- Listar usuarios (filtro por rol y por estado), dar de alta un funcionario o una autoridad (cédula, correo, contraseña inicial), asignar y quitar roles, activar y desactivar cuentas.
- Reglas: un administrador no se puede quitar su propio rol ni desactivarse; no se puede dejar el sistema sin administradores.
- Cada operación queda en la auditoría (tabla de Mateo, D4; mismo formato que usa Dámaso en U6).
- **Terminado:** probado en Docker; un no administrador recibe 403.

### U3 — Revocación efectiva (M · 2 pts)
- El filtro, además de validar el token, revisa en la base que la cuenta siga **activa** y tenga el **rol** que pide el endpoint. Si se desactivó → 401 con un código claro (por ejemplo `ACCOUNT_DISABLED`). Si se le quitó el rol → 403.
- Documentarlo en `docs/auth.md` y en el contrato (lo usa Juan en M15 y M16).
- **Terminado:** se desactiva un chofer y su siguiente pedido desde la app falla al instante, sin esperar a que venza el token.

### U3b — Tests (S · 1 pt)
- Tests del EJB de U2 (reglas del administrador) y de U3 (cuenta desactivada, rol quitado).

## Ramas sugeridas
`chore/secretos-compose` · `test/auth-filter` · `feature/admin-usuarios` · `feature/revocacion`
