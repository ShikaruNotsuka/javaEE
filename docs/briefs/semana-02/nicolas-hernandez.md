# Brief S2 — Nicolás Hernández — Backend (login con gub.uy)

## Contexto

Tu token propio (B1) ya está en `main` y lo usan la web, la API del chofer y la app. Ahora tenemos credenciales de prueba de **ID Uruguay**, así que esta semana se integra el login con **Usuario gub.uy** (CU-01), que la letra exige para los ciudadanos. Como sos el dueño de la autenticación, te toca el backend: gub.uy valida a la persona y nuestro backend sigue emitiendo **su** token, así que el resto del sistema no cambia.

## Datos de la integración

- Descubrimiento: `https://auth-testing.iduruguay.gub.uy/oidc/v1/.well-known/openid-configuration`
- Scopes: `openid document email` → cédula en `numero_documento`, correo en `email`.
- id_token firmado con RS256 o HS256 (claves en `jwks_uri`).
- Retornos registrados: **solo** `http://localhost` y `http://localhost:8080` (coincidencia exacta).
- `client_id` y `client_secret`: por canal privado; en el `.env` como `GUBUY_CLIENT_ID` y `GUBUY_CLIENT_SECRET`. **Nunca en el repo.**
- Prueba manual sin código: `https://openidconnect.net` (su callback está registrado) para ver el id_token real.

## Tareas

### G0 — Contrato `docs/auth-gubuy.md` (incluido en G1) — ⚠️ día 1
- Flujo completo (web y app), endpoints, parámetros, cómo vuelve el token a la web y a la app (deep link `cargauy://login`), errores. Lo usan Lucas (G3) y Nicolás C (G4) para arrancar sin esperar la implementación.

### G1 — Login con gub.uy en el backend (L · 3 pts)
- `GET /api/auth/gubuy/login?client=web|app`: genera `state` y `nonce` (sin sesión en el servidor: por ejemplo, firmados con `JWT_SECRET` o en una cookie firmada) y redirige al `authorization_endpoint`.
- `GET /api/auth/gubuy/callback`: valida `state`, canjea el `code` en el `token_endpoint` con el `client_secret`, **valida el id_token** (firma, `iss`, `aud` = client_id, `exp`, `nonce`) y obtiene cédula y correo.
- **Primer ingreso (CU-01):** busca el `app_user` por cédula; si no existe, lo crea con cédula y correo **sin roles** (los roles los asigna otro flujo).
- Emite **nuestro** token (mismo formato que `POST /auth/login`) y lo devuelve a la web o a la app.
- **Terminado:** con un usuario de prueba de ID Uruguay se obtiene nuestro token; tests de la validación del id_token (firma inválida, `nonce` o `state` incorrectos, vencido).

### G2 — Retorno en la raíz y configuración (M · 2 pts)
- gub.uy solo vuelve a `http://localhost:8080/`: agregar en WildFly una página o redirección en el **contexto raíz** que reenvíe `code` y `state` a `/carga-uy/api/auth/gubuy/callback` (por ejemplo, en `welcome-content` del contenedor o un WAR mínimo en `/`).
- Variables `GUBUY_*` en `docker-compose.yml`, `.env.example` (sin valores reales) y README; documentar que para probar gub.uy hace falta `APP_HTTP_PORT=8080`.
- Logout: redirigir al `end_session_endpoint` (retorno `http://localhost:8080/logout`).
- **Terminado:** con Docker en el 8080, el flujo completo funciona desde el navegador.

### I1 — Secretos fuera del compose (S · 1 pt)
- `docker-compose.yml` trae una clave `JWT_SECRET` real como valor por defecto; sacarla. Lo mismo para cualquier valor de gub.uy. Sin la variable, el compose avisa con un mensaje claro.

### B8 — Test de integración del filtro (S · 1 pt)
- Tests de `AuthenticationFilter`: sin token → 401; token inválido → 401; rol incorrecto → 403; `@PermitAll` pasa. Que los endpoints nuevos de gub.uy sean `@PermitAll` y queden cubiertos.

## Ramas sugeridas
`feature/gubuy-backend` · `chore/secretos-compose` · `test/auth-filter`
