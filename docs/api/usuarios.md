# API de usuarios, roles y revocación (U0)

> Contrato de U0 · Semana 3
> Implementación: U1 (primer administrador), U2 (API del administrador), U3 (revocación efectiva).
> Lo usan: Mateo (W8), Nicolás C (W12) y Juan (M15, M16 y Q1).
> Si algo de este contrato tiene que cambiar, avisar en el grupo **antes** de modificarlo.

**Estado:** implementado (U1, U2 y U3) · 05/11/2026

**URL base:** `http://localhost:8080/carga-uy/api` (ver `docs/auth.md`).
Todos los endpoints de este documento, salvo el login, requieren `Authorization: Bearer <token>`.

### Cambios desde el borrador del 28/10

- **Roles que asigna el administrador (`POST /admin/usuarios` y `PUT /admin/usuarios/{id}/roles/{role}`):** solo `ADMINISTRATOR`, `AUTHORITY` y `OFFICIAL`. `RESPONSIBLE` lo da el funcionario al aprobar la solicitud de empresa y `DRIVER` lo da el responsable al vincular al chofer.
- **Validaciones nuevas:** el alta sin roles da 400, `PUT .../estado` sin el campo `active` da 400, y `?role=` con un rol inexistente da 400.
- **Detalles definidos:** los roles se devuelven en orden alfabético, `createdAt` va en UTC, y se documenta el formato exacto de la auditoría.
- **Mensaje de cuenta desactivada:** *"Tu cuenta fue desactivada. Contactate con un administrador."*

---

## 1. Login del backoffice

El backoffice **usa el mismo login** que el resto del sistema: `POST /auth/login` (ver `docs/auth.md`).
No hay un endpoint aparte.

- La web mira `user.roles` en la respuesta y decide a qué pantalla ir.
- Ocultar menús es solo comodidad: **el servidor valida el rol en cada endpoint** (`@RolesAllowed` en el Resource y `AccessControl` en el EJB).

### Menú por rol (para W12)

| Rol | Dónde entra | Qué ve |
|---|---|---|
| `ADMINISTRATOR` | Backoffice | Usuarios (W8) y auditoría (W13) |
| `OFFICIAL` | Backoffice | Solicitudes de empresa y empresas (W9) |
| `AUTHORITY` | Backoffice | Por ahora, nada (indicadores y reportes quedan para más adelante) |
| `RESPONSIBLE` | Frontoffice | Su empresa: vehículos, guías, viajes y choferes |
| `DRIVER` | App móvil | Sus viajes |
| *(sin roles)* | Frontoffice | "Registrar mi empresa" (W10) |

Un usuario puede tener varios roles: se muestran todas las opciones que le correspondan.

### Login con la cuenta desactivada

| Código | `error` | Cuándo |
|---|---|---|
| 401 | `INVALID_CREDENTIALS` | Email o contraseña incorrectos |
| 401 | `ACCOUNT_DISABLED` | Email y contraseña correctos, pero la cuenta está desactivada |

`ACCOUNT_DISABLED` se devuelve **solo si la contraseña es correcta**, para no revelar qué cuentas existen.

```json
{ "authenticated": false, "error": "ACCOUNT_DISABLED", "message": "Tu cuenta fue desactivada. Contactate con un administrador." }
```

---

## 2. Primer administrador (U1)

No existe ninguna forma de obtener el rol `ADMINISTRATOR` desde la API pública: `POST /auth/signup` crea la cuenta **sin roles**.
El primer administrador se crea así:

| Entorno | Mecanismo |
|---|---|
| Desarrollo | Script `scripts/dev/create-admin.sql`: crea `admin@demo.carga.uy` / `Demo1234` (cédula `00000001`) con rol `ADMINISTRATOR`. Se puede correr más de una vez sin duplicar nada. **Solo para desarrollo y demos** |
| Despliegue (Docker) | `AdminBootstrapBean`, al desplegar, lee `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_NATIONAL_ID` y `BOOTSTRAP_ADMIN_PASSWORD` (mínimo 8 caracteres) y crea ese administrador **solo si todavía no hay ningún administrador activo** |

Reglas del bootstrap:

- Si falta alguna variable o ya hay un administrador activo, no hace nada.
- **Nunca promueve una cuenta existente.** Si el email o la cédula ya están registrados, no hace nada: así nadie puede registrarse antes con ese email para quedarse con el rol.
- Deja una línea en el log que empieza con `Bootstrap de administrador:` (`docker compose logs carga-app | Select-String "Bootstrap"`).
- Una vez creado el administrador, conviene vaciar al menos `BOOTSTRAP_ADMIN_PASSWORD` del `.env`.

Los demás administradores los da de alta un administrador con la API de la sección 3.

---

## 3. API del administrador (U2)

Todos los endpoints exigen el rol **`ADMINISTRATOR`** (sin el rol → `403 FORBIDDEN`).

| Método | Ruta | Cuerpo | Respuesta OK |
|---|---|---|---|
| `GET` | `/admin/usuarios` | — | **200** · lista de usuarios (filtros abajo) |
| `GET` | `/admin/usuarios/{id}` | — | **200** · un usuario |
| `POST` | `/admin/usuarios` | Alta (ver abajo) | **201** · el usuario creado |
| `PUT` | `/admin/usuarios/{id}/roles/{role}` | — | **200** · el usuario con el rol agregado |
| `DELETE` | `/admin/usuarios/{id}/roles/{role}` | — | **200** · el usuario sin ese rol |
| `PUT` | `/admin/usuarios/{id}/estado` | `{ "active": false }` | **200** · el usuario actualizado |

Agregar o quitar un rol y cambiar el estado son operaciones **idempotentes**: repetirlas no da error, devuelven el usuario como quedó y no se vuelven a auditar.

Los roles se aceptan en mayúsculas o minúsculas (`official` = `OFFICIAL`), tanto en la ruta como en el cuerpo y en los filtros.

### Usuario (JSON)

```json
{
  "id": 12,
  "nationalId": "45678901",
  "email": "funcionario@cargauy.uy",
  "active": true,
  "roles": ["AUTHORITY", "OFFICIAL"],
  "companyId": null,
  "createdAt": "2026-11-04T13:27:40.510799Z"
}
```

| Campo | Tipo | Notas |
|---|---|---|
| `id` | número | Lo genera el servidor |
| `nationalId` | texto | Cédula. Única |
| `email` | texto | En minúsculas. Único |
| `active` | booleano | `false` = cuenta desactivada: no puede loguearse y sus tokens dejan de servir (sección 4) |
| `roles` | lista de texto | `ADMINISTRATOR`, `AUTHORITY`, `DRIVER`, `OFFICIAL` o `RESPONSIBLE`, en **orden alfabético**. Puede estar vacía |
| `companyId` | número o `null` | Empresa a la que pertenece (`company_membership`). **Solo lectura** en esta API |
| `createdAt` | texto, fecha y hora ISO-8601 en **UTC** (`Z`) | Solo lectura. La web la puede mostrar en hora de Montevideo |

Nunca se devuelve la contraseña ni su hash.

### `GET /admin/usuarios`

Filtros opcionales por query string:

| Parámetro | Ejemplo | Efecto |
|---|---|---|
| `role` | `?role=DRIVER` | Solo usuarios con ese rol. Un rol inexistente da 400 |
| `active` | `?active=false` | Solo activos (`true`) o solo desactivados (`false`) |
| `q` | `?q=4567` | Busca en email o cédula: contiene el texto, sin distinguir mayúsculas |

Se pueden combinar (`?role=DRIVER&active=true&q=gmail`). La lista viene ordenada por email y es `[]` si no hay resultados. Sin paginación por ahora.

### `POST /admin/usuarios`: alta de un usuario interno

Crea un **funcionario, una autoridad u otro administrador**, con contraseña inicial.

```json
{
  "nationalId": "45678901",
  "email": "funcionario@cargauy.uy",
  "password": "inicial123",
  "roles": ["OFFICIAL"]
}
```

| Campo | Obligatorio | Reglas |
|---|---|---|
| `nationalId` | Sí | Se recortan los espacios. Única |
| `email` | Sí | Formato válido. Se guarda en minúsculas y sin espacios. Único (sin distinguir mayúsculas) |
| `password` | Sí | Mínimo 6 caracteres |
| `roles` | Sí | Al menos uno, solo entre `ADMINISTRATOR`, `AUTHORITY` y `OFFICIAL`. Los repetidos se ignoran |

El usuario se crea **activo** y **sin empresa** (`companyId: null`). Los choferes y responsables no se crean acá: se registran con el signup y reciben el rol en su flujo de empresas (ver `docs/api/empresas.md`).

### `PUT` y `DELETE /admin/usuarios/{id}/roles/{role}`

El administrador puede asignar (`PUT`) los roles internos (**`ADMINISTRATOR`, `AUTHORITY` y `OFFICIAL`**) y quitar (`DELETE`) roles, con estas aclaraciones:

- `RESPONSIBLE` y `DRIVER` **no los asigna el administrador** (`PUT` devuelve `400 VALIDATION_ERROR`): el rol `RESPONSIBLE` lo da el funcionario al aprobar la solicitud de empresa y `DRIVER` lo da el responsable al vincular al chofer por cédula (ver `docs/api/empresas.md`).
- El cambio tiene efecto **en el siguiente pedido** del usuario afectado, sin esperar a que venza su token (sección 4).

### `PUT /admin/usuarios/{id}/estado`

```json
{ "active": false }
```

- Desactivar: el usuario no puede loguearse y su siguiente pedido recibe `401 ACCOUNT_DISABLED`, aunque su token no haya vencido.
- Activar: vuelve a poder loguearse, con los roles que tenía. Su token anterior vuelve a servir si no venció.
- Si falta `active` (o el cuerpo está vacío) → 400. Nunca se interpreta como `false`.

### Reglas del administrador

| Regla | Error |
|---|---|
| Un administrador no puede quitarse su propio rol `ADMINISTRATOR` (otros roles propios, sí) | 409 `SELF_MODIFICATION_NOT_ALLOWED` |
| Un administrador no puede desactivarse a sí mismo | 409 `SELF_MODIFICATION_NOT_ALLOWED` |
| No se puede quitar el rol ni desactivar al **último administrador activo** (*) | 409 `LAST_ADMINISTRATOR` |
| Rol inexistente en la ruta, en `roles` o en `?role=` | 400 `VALIDATION_ERROR` |
| Un rol no permitido en el alta o al asignar rol (`RESPONSIBLE` o `DRIVER`) | 400 `VALIDATION_ERROR` |
| Alta sin roles, sin cédula, con email inválido o con contraseña corta | 400 `VALIDATION_ERROR` |
| `PUT .../estado` sin el campo `active` | 400 `VALIDATION_ERROR` |
| Email o cédula ya registrados | 409 `EMAIL_ALREADY_EXISTS` / `NATIONAL_ID_ALREADY_EXISTS` |
| El usuario `{id}` no existe | 404 `NOT_FOUND` |

Estas reglas se validan **en el EJB** (`AdminUserBean`), no solo en el Resource.

(*) En el uso normal de la API no se llega a este caso: quien llama ya es un administrador activo, y quitarse el rol a uno mismo lo frena antes `SELF_MODIFICATION_NOT_ALLOWED`. La regla queda como segunda barrera, por ejemplo ante dos pedidos simultáneos. Está cubierta por `AdminUserBeanTest`.

### Auditoría

Cada operación que **cambia algo** queda registrada en `audit_log` (D4), con el mismo formato que usa U6. Las operaciones idempotentes que no cambian nada y las rechazadas no se registran.

| Operación | `action` | `details` (ejemplo) |
|---|---|---|
| Alta de usuario | `USER_CREATED` | `Usuario func@cargauy.uy (cedula 45678901). Roles: OFFICIAL` |
| Agregar rol | `ROLE_ASSIGNED` | `Usuario func@cargauy.uy (cedula 45678901). Rol AUTHORITY` |
| Quitar rol | `ROLE_REMOVED` | `Usuario func@cargauy.uy (cedula 45678901). Rol AUTHORITY` |
| Desactivar | `USER_DEACTIVATED` | `Usuario chofer@demo.carga.uy (cedula 87654321)` |
| Activar | `USER_ACTIVATED` | `Usuario chofer@demo.carga.uy (cedula 87654321)` |

Campos comunes: `entity_type` = `APP_USER`, `entity_id` = id del usuario afectado, `performed_by` = **email del administrador** que hizo la operación y `performed_at` = cuándo.

> Si la base local se creó antes del 28/10, no tiene la tabla `audit_log` y las operaciones del administrador dan 500. Aplicar la migración (es idempotente):
> `Get-Content supabase/migrations/20261028_000003_company_applications_and_audit.sql | docker exec -i carga-db psql -U postgres -d postgres`

### Errores (formato)

```json
{ "error": "SELF_MODIFICATION_NOT_ALLOWED", "message": "Un administrador no puede quitarse su propio rol ni desactivarse." }
```

| Código | `error` | Cuándo |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Datos faltantes o inválidos (ver reglas) |
| 401 | `MISSING_TOKEN` / `INVALID_TOKEN` / `ACCOUNT_DISABLED` | Ver sección 4 |
| 403 | `FORBIDDEN` | El usuario no es `ADMINISTRATOR` |
| 404 | `NOT_FOUND` | El usuario no existe |
| 409 | `EMAIL_ALREADY_EXISTS` · `NATIONAL_ID_ALREADY_EXISTS` · `SELF_MODIFICATION_NOT_ALLOWED` · `LAST_ADMINISTRATOR` | Ver reglas |

### Archivos

| Módulo | Archivo | Qué es |
|---|---|---|
| `carga-web` | `AdminUserResource.java` | Endpoints `/admin/usuarios` (`@RolesAllowed(ADMINISTRATOR)`) |
| `carga-common` | `AdminUserService.java` | Contrato del EJB |
| `carga-common` | `dto/AdminUserDto.java`, `dto/AdminUserCreateDto.java`, `dto/UserStatusDto.java` | El usuario, el alta y el cambio de estado tal como viajan en la API |
| `carga-ejb` | `AdminUserBean.java` | Reglas, roles, estado y auditoría |
| `carga-ejb` | `AdminBootstrapBean.java` | Primer administrador por variables de entorno (U1) |
| `carga-web` (test) | `AdminUserBeanTest.java` | Tests de las reglas del administrador (U3b) |

---

## 4. Revocación efectiva (U3)

**Antes:** el filtro confiaba en los roles guardados dentro del token, que dura 12 h. Quitar un rol o desactivar una cuenta no tenía efecto hasta que el token vencía.

**Ahora:** en cada pedido protegido, además de verificar la firma del token, `AuthenticationFilter` **lee el usuario en la base** (`AuthService.findById`) y usa sus datos actuales:

| Situación | Respuesta |
|---|---|
| Token ausente | 401 `MISSING_TOKEN` |
| Token adulterado o vencido | 401 `INVALID_TOKEN` |
| El usuario del token ya no existe | 401 `INVALID_TOKEN` |
| La cuenta está **desactivada** | 401 `ACCOUNT_DISABLED` |
| La cuenta está activa pero **ya no tiene el rol** que pide el endpoint | 403 `FORBIDDEN` |
| Todo bien | Sigue, con los roles y la empresa **actuales** (no los del token) |

```json
{ "authenticated": false, "error": "ACCOUNT_DISABLED", "message": "Tu cuenta fue desactivada. Contactate con un administrador." }
```

- Los roles que vienen dentro del token pasan a ser **solo informativos**. No se emite un token nuevo cuando cambian los roles.
- `GET /auth/me` devuelve los datos **actuales** de la base. Sirve para refrescar el menú después de un cambio de roles.

### Qué hace cada cliente

| Respuesta | Web (W12) | App (M15 y M16) |
|---|---|---|
| 401 `ACCOUNT_DISABLED` | Borrar el token y mostrar "Tu cuenta fue desactivada" en el login | Borrar el token, mostrar el mensaje e ir al login. **No descartar** los eventos pendientes de sincronizar |
| 401 `INVALID_TOKEN` o `MISSING_TOKEN` | Borrar el token e ir al login | Igual. Reintentar los pendientes después de loguearse |
| 403 `FORBIDDEN` | **No** desloguear. Mostrar "sin permiso" y llamar a `GET /auth/me` para rehacer el menú | **No** desloguear. Llamar a `GET /auth/me`: si ya no tiene `DRIVER`, mostrar "Ya no tenés acceso como chofer" |

**M16 (revalidar el acceso):** al abrir la app y antes de sincronizar, llamar a `GET /auth/me` y aplicar la tabla de arriba.
