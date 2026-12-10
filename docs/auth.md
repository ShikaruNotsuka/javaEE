# API de autenticación (token JWT)

> Contrato de B1 · Responsable: Nicolás Hernández
> Si algo de este contrato tiene que cambiar, avisar en el grupo **antes** de modificarlo.

## Resumen

1. El cliente hace **login** y recibe un `token`.
2. Guarda el token.
3. Lo envía en **todos** los pedidos siguientes con el header:
   ```
   Authorization: Bearer <token>
   ```
4. El servidor **no guarda sesión**. Si el token falta, es inválido o venció → `401`.

**URL base:** `http://localhost:8080/carga-uy/api`
Desde el **emulador Android**: `http://10.0.2.2:8080/carga-uy/api` (`10.0.2.2` es el `localhost` de la PC).

---

## Endpoints

| Método | Ruta | ¿Token? | Para qué |
|---|---|---|---|
| `POST` | `/auth/login` | No | Iniciar sesión y obtener el token |
| `POST` | `/auth/signup` | No | Registrarse (devuelve token igual que el login) |
| `GET` | `/auth/me` | **Sí** | ¿Quién soy? ¿Mi token sigue siendo válido? |
| `GET` | `/health` | No | ¿El servidor y la base están vivos? |

No hay endpoint de logout: **cerrar sesión = borrar el token en el cliente.**

### `POST /auth/login`

**Request**
```http
POST /carga-uy/api/auth/login
Content-Type: application/json

{ "email": "chofer@demo.uy", "password": "123456" }
```

**200 OK**
```json
{
  "authenticated": true,
  "message": "Login correcto.",
  "token": "eyJhbGciOiJIUzI1NiJ9....",
  "tokenType": "Bearer",
  "expiresIn": 43200,
  "user": {
    "id": 7,
    "email": "chofer@demo.uy",
    "nationalId": "12345678",
    "active": true,
    "roles": ["DRIVER"],
    "companyId": 3
  }
}
```

- `expiresIn`: duración del token en **segundos** (43200 = 12 h).
- `roles`: lista; un usuario puede tener más de uno.
- `companyId`: `null` si el usuario no pertenece a una empresa.

**Errores**
| Código | `error` | Cuándo |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Falta el email/password o el email no tiene formato válido |
| 401 | `INVALID_CREDENTIALS` | Email o contraseña incorrectos |
| 401 | `ACCOUNT_DISABLED` | Email y contraseña correctos, pero la cuenta está desactivada |

### `POST /auth/signup`

**Request**
```json
{ "nationalId": "12345678", "email": "nuevo@demo.uy", "password": "123456" }
```

**201 Created** → misma respuesta que el login (con `token`). Un usuario recién registrado tiene `roles: []`.

**Errores**
| Código | `error` | Cuándo |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Datos faltantes o inválidos (password mínimo 6 caracteres) |
| 409 | `EMAIL_ALREADY_EXISTS` | El email ya está registrado |
| 409 | `NATIONAL_ID_ALREADY_EXISTS` | El documento ya está registrado |

### `GET /auth/me`

**Request**
```http
GET /carga-uy/api/auth/me
Authorization: Bearer eyJhbGciOiJIUzI1NiJ9....
```

**200 OK** → solo el usuario (sin envoltorio):
```json
{ "id": 7, "email": "chofer@demo.uy", "nationalId": "12345678", "active": true, "roles": ["DRIVER"], "companyId": 3 }
```

---

## Errores de autenticación (cualquier endpoint protegido)

Todos los errores tienen el mismo formato:
```json
{ "authenticated": false, "error": "INVALID_TOKEN", "message": "Token invalido o vencido." }
```
**Revocación inmediata:** en cada pedido el servidor lee el usuario en la base. Desactivar una cuenta o quitar un rol tiene efecto en el **siguiente pedido**, sin esperar a que venza el token. Los roles dentro del token son solo informativos. Ver `docs/api/usuarios.md`, sección 4.

| Código | `error` | Qué hacer en el cliente |
|---|---|---|
| 401 | `MISSING_TOKEN` | No se envió el header → ir al login |
| 401 | `INVALID_TOKEN` | Token adulterado o **vencido** → borrar el token e ir al login |
| 403 | `FORBIDDEN` | El token es válido pero el rol no tiene permiso → mostrar "sin permiso" (no desloguear) |
| 401 | `ACCOUNT_DISABLED` | La cuenta fue desactivada (también en el login, si la contraseña es correcta) → borrar el token y mostrar "Tu cuenta fue desactivada" |

**Roles posibles:** `AUTHORITY`, `ADMINISTRATOR`, `OFFICIAL`, `RESPONSIBLE`, `DRIVER`

---

## Instructivo rápido

### Web (JavaScript)

```js
const API = "/carga-uy/api";

// Login: guardar el token
const res = await fetch(`${API}/auth/login`, {
  method: "POST",
  headers: { "Content-Type": "application/json" },
  body: JSON.stringify({ email, password })
});
const data = await res.json();
if (res.ok) sessionStorage.setItem("cargauy.token", data.token);

// Cualquier pedido protegido: enviar el token
const token = sessionStorage.getItem("cargauy.token");
const r = await fetch(`${API}/auth/me`, {
  headers: { "Authorization": `Bearer ${token}` }
});
if (r.status === 401) { sessionStorage.removeItem("cargauy.token"); /* ir al login */ }

// Logout
sessionStorage.removeItem("cargauy.token");
```

Recomendación: centralizar todos los `fetch` en **una** función que agregue el header siempre
(ver `carga-web/src/main/webapp/assets/js/auth.js`, función `requestJson`).

### Android (Kotlin + OkHttp/Retrofit)

Agregar el token automáticamente con un interceptor:

```kotlin
class AuthInterceptor(private val tokenStore: TokenStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = tokenStore.get()
        val request = if (token != null)
            chain.request().newBuilder().header("Authorization", "Bearer $token").build()
        else chain.request()
        return chain.proceed(request)
    }
}
```

- Guardar el token después del login (por ejemplo, en `DataStore` o `SharedPreferences`).
- Ante un **401**: borrar el token y volver a la pantalla de login.
- **Modo offline:** el token dura 12 h. Si al sincronizar eventos llega un 401, pedir login de nuevo y **reintentar** el envío pendiente (no descartarlo).
- Al abrir la app: si hay token guardado, llamar a `GET /auth/me` para saber si sigue siendo válido.

### Backend (nuevos endpoints en `carga-web`)

El filtro ya valida el token. En un Resource nuevo solo hay que declarar quién puede entrar:

```java
@Path("/empresa/vehiculos")
@RolesAllowed(Roles.RESPONSIBLE)                 // sin el rol → 403
public class VehicleResource {

    @GET
    public Response list(@Context SecurityContext sc) {
        AuthenticatedUser user = ((AuthenticatedPrincipal) sc.getUserPrincipal()).getUser();
        // user.getId(), user.getRoles(), user.getCompanyId()
        ...
    }
}
```

| Anotación | Efecto |
|---|---|
| `@PermitAll` | Público, no pide token |
| *(ninguna)* | Exige token válido, cualquier rol |
| `@RolesAllowed(Roles.X)` | Exige token válido **y** el rol X (si no, 403) |

> ⚠️ `@RolesAllowed` va en los **Resources** (`carga-web`), **nunca en los EJBs**: WildFly lo validaría con su propio sistema de usuarios y rechazaría todo.
> Los EJBs reciben el `AuthenticatedUser` como parámetro para controlar empresa/datos.

---

## Probar rápido (PowerShell)

```powershell
$base = "http://localhost:8080/carga-uy/api"

# Login
$r = Invoke-RestMethod -Method Post -Uri "$base/auth/login" -ContentType 'application/json' `
       -Body '{"email":"prueba@mail.com","password":"123456"}'
$r.token

# Endpoint protegido con token
Invoke-RestMethod -Uri "$base/auth/me" -Headers @{ Authorization = "Bearer $($r.token)" }
```

Con `curl` (Linux / Git Bash):
```bash
TOKEN=$(curl -s -X POST http://localhost:8080/carga-uy/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"prueba@mail.com","password":"123456"}' | sed -E 's/.*"token":"([^"]+)".*/\1/')

curl -s http://localhost:8080/carga-uy/api/auth/me -H "Authorization: Bearer $TOKEN"
```

Para dar un rol a un usuario de prueba:
```sql
insert into app_user_role(user_id, role_id)
select u.id, r.id from app_user u, app_role r
where u.email = 'prueba@mail.com' and r.role = 'RESPONSIBLE';
```

## Configuración para levantar el backend

Cada integrante necesita en su `.env` una clave propia (nunca se sube al repo):
```
JWT_SECRET=<mínimo 32 caracteres aleatorios>
```
Generarla con `openssl rand -base64 48` (Linux) o en PowerShell:
```powershell
$b = New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```
Sin `JWT_SECRET`, con Docker el compose no arranca (avisa qué falta); con WildFly local, el login responde **500**. Después de agregarla, reiniciar WildFly (o `docker-stop` + `docker-start`).

## Ingreso con Keycloak (CU-01)

Keycloak reemplaza a gub.uy como proveedor de identidad (ver `docs/adr/keycloak-proveedor-identidad.md`). Con `docker compose up` no hay que configurar nada:

- **Keycloak** corre en `http://localhost:8090` y usa el realm `carga-uy` de `keycloak/realm-carga-uy.json`. Su consola de administración es `admin` / `admin`, o lo que digan `KEYCLOAK_ADMIN_USER` y `KEYCLOAK_ADMIN_PASSWORD`.
- **El botón "Ingresar con Keycloak"** de `http://localhost:8080/carga-uy/` lleva a la pantalla de Keycloak y vuelve logueado con la cédula del usuario.

| Usuario | Cédula | Qué pasa al entrar |
|---|---|---|
| `responsable` | 12345678 | Entra como el responsable del seed `seed-chofer-demo.sql` |
| `chofer` | 87654321 | Entra como el chofer del seed (app móvil) |
| `autoridad` | 90000019 | Entra como la autoridad del seed `seed-fiscalizacion-support.sql` (por el backoffice) |
| `funcionario` | 90000029 | Entra como el funcionario del seed `seed-fiscalizacion-support.sql` (pantalla de ingreso web) |
| `ciudadano` | 45678901 | Usuario nuevo: queda registrado sin roles |
| `sincedula` | — | No tiene cédula: vuelve al ingreso con "No se pudo ingresar con Keycloak" |

La contraseña de todos es `Demo1234`, solo para desarrollo.

La cédula de Keycloak tiene que coincidir con la de la base. El sistema busca al usuario por cédula: si no lo encuentra, lo da de alta con el correo de Keycloak, y si ese correo ya lo tiene otro usuario, el ingreso falla con "No se pudo ingresar con Keycloak". Pasa, por ejemplo, si `responsable` y `chofer` se cargaron con el seed de `DEPLOY.md` (cédulas 11111111 y 22222222); se arregla cargando `scripts/dev/seed-chofer-demo.sql` o cambiando la cédula en la base.

El realm no permite autoregistro (`registrationAllowed: false`): las cuentas las crea el administrador. Si cada uno escribiera su cédula al registrarse, cualquiera podría poner la de otra persona y entrar como ella, porque carga.uy confía en la cédula que manda el proveedor (con ID Uruguay, la verifica el Estado).

Variables de `carga-app`:
- `OIDC_ISSUER`, `OIDC_CLIENT_ID`, `OIDC_CLIENT_SECRET` y `OIDC_REDIRECT_URI`. El compose les da valores para el Keycloak local.
- `OIDC_SCOPE` es opcional; por defecto vale `openid email profile`.
- Las URL de autorización, token y userinfo salen del discovery de `OIDC_ISSUER`.
