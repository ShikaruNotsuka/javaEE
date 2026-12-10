# API de vehículos (B2)

> Feature `feature/api-vehiculos` · Responsable: Nicolás Hernández
> Cierra también el punto pendiente de B1: **los EJBs validan rol y empresa**.

## Resumen

ABM (alta, baja, modificación y listado) de los vehículos de una empresa.

- Solo puede usarlo un usuario con rol **`RESPONSIBLE`** que pertenezca a una empresa.
- Cada responsable ve y modifica **solo los vehículos de su empresa**.
- La empresa se toma **siempre del token**, nunca del cuerpo del pedido (el JSON no tiene `companyId`).
- Respeta el contrato que usa la pantalla de Lucas (`vehiculos.html` / `vehiculos.js`, ver `FRONTOFFICE.md`).

**URL base:** `http://localhost:8080/carga-uy/api`
Todos los endpoints requieren `Authorization: Bearer <token>` (ver `docs/auth.md`).

---

## Endpoints

| Método | Ruta | Cuerpo | Respuesta OK |
|---|---|---|---|
| `GET` | `/empresa/vehiculos` | — | **200** · lista de vehículos de la empresa (`[]` si no hay), ordenada por matrícula |
| `POST` | `/empresa/vehiculos` | Vehículo (sin `id`) | **201** · el vehículo creado, con su `id` |
| `PUT` | `/empresa/vehiculos/{id}` | Vehículo (sin `id`) | **200** · el vehículo actualizado |
| `DELETE` | `/empresa/vehiculos/{id}` | — | **204** · sin contenido |

### Vehículo (JSON)

```json
{
  "id": 4,
  "plate": "SAB 1234",
  "brand": "Volvo",
  "model": "FH",
  "weight": 8200.00,
  "capacity": 25000.00,
  "permit": "P-001",
  "itvExpiresOn": "2027-06-30",
  "permitStartOn": "2026-10-21",
  "permitExpiresOn": "2027-09-30"
}
```

| Campo | Tipo | Obligatorio | Notas |
|---|---|---|---|
| `id` | número | — | Lo genera el servidor. No se envía en POST/PUT |
| `plate` | texto (máx. 20) | Sí | Se recorta y se pasa a **mayúsculas**. Única en todo el sistema |
| `brand` | texto (máx. 80) | Sí | |
| `model` | texto (máx. 100) | Sí | |
| `weight` | número | Sí | Mayor que 0. Se redondea a 2 decimales |
| `capacity` | número | Sí | Capacidad de carga. Mayor que 0. Se redondea a 2 decimales |
| `permit` | texto (máx. 100) | Sí | Número de permiso |
| `itvExpiresOn` | fecha `AAAA-MM-DD` | Sí | Vencimiento de la ITV |
| `permitStartOn` | fecha `AAAA-MM-DD` | **No** | Inicio del permiso. Si no se envía: **hoy** al crear, se **mantiene** al editar |
| `permitExpiresOn` | fecha `AAAA-MM-DD` | Sí | Vencimiento del permiso |

---

## Reglas de validación

| Regla | Cuándo | Error |
|---|---|---|
| Campos obligatorios completos y dentro del largo máximo | Crear y editar | 400 |
| Peso y capacidad mayores que 0 | Crear y editar | 400 |
| Fechas con formato `AAAA-MM-DD` | Crear y editar | 400 |
| El permiso no puede vencer antes de su inicio | Crear y editar | 400 |
| ITV y permiso **vigentes** (hoy o posterior) | **Solo al crear** (al editar se permite mantener fechas vencidas) | 400 |
| Matrícula única | Crear y editar | 409 |
| No se puede borrar un vehículo con viajes registrados | Borrar | 409 |
| El vehículo tiene que existir y ser **de tu empresa** | Editar y borrar | 404 |

"Hoy" se calcula con la zona horaria `America/Montevideo`.

---

## Errores

Todos los errores tienen el mismo formato; el front muestra `message`:

```json
{ "error": "PLATE_ALREADY_EXISTS", "message": "Ya existe un vehiculo con la matricula SAB 1234." }
```

| Código | `error` | Cuándo |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Datos faltantes o inválidos (ver reglas) |
| 401 | `MISSING_TOKEN` / `INVALID_TOKEN` | Sin token, token inválido o vencido |
| 403 | `FORBIDDEN` | El usuario no es `RESPONSIBLE`, o no pertenece a ninguna empresa |
| 404 | `NOT_FOUND` | El vehículo no existe **o es de otra empresa** (no se distingue a propósito, para no revelar qué vehículos existen en otras empresas) |
| 409 | `PLATE_ALREADY_EXISTS` | La matrícula ya está registrada |
| 409 | `VEHICLE_HAS_TRIPS` | Se intentó borrar un vehículo con viajes |

---

## Cómo funciona (flujo)

```text
vehiculos.js  ──►  AuthenticationFilter   ¿token válido? ¿rol RESPONSIBLE?        → 401 / 403
                         ▼
                   VehicleResource         saca el usuario del token (CurrentUser)
                         ▼
                   VehicleBean (EJB)       AccessControl: rol + empresa             → 403
                                           validaciones, matrícula única            → 400 / 409
                                           solo vehículos de SU empresa             → 404
                         ▼
                   tabla vehicle
Errores: ServiceException → ServiceExceptionMapper (400/404/409)
         AccessDeniedException → AccessDeniedExceptionMapper (403)
```

### Archivos

| Módulo | Archivo | Qué es |
|---|---|---|
| `carga-common` | `VehicleService.java` | Contrato del servicio (`list`, `create`, `update`, `delete`) |
| `carga-common` | `dto/VehicleDto.java` | El vehículo tal como viaja en la API |
| `carga-common` | `ServiceException.java` | Error de negocio: `VALIDATION`, `NOT_FOUND`, `CONFLICT` |
| `carga-common` | `AccessControl.java` | Controles de rol y empresa para los EJBs |
| `carga-common` | `AccessDeniedException.java` | Error "sin permiso" |
| `carga-ejb` | `VehicleBean.java` | Lógica: autorización, validaciones y acceso a la base |
| `carga-web` | `VehicleResource.java` | Endpoints `/empresa/vehiculos` |
| `carga-web` | `security/CurrentUser.java` | Obtiene el usuario del token en un Resource |
| `carga-web` | `security/ServiceExceptionMapper.java` | `ServiceException` → 400 / 404 / 409 |
| `carga-web` | `security/AccessDeniedExceptionMapper.java` | `AccessDeniedException` → 403 |

---

## Para reutilizar en otros endpoints (B3, B4, B5…)

Las piezas de error y autorización **no son exclusivas de vehículos**:

```java
// En el Resource (carga-web): obtener el usuario del token
AuthenticatedUser user = CurrentUser.from(securityContext);

// En el EJB (carga-ejb): controlar rol y empresa
AccessControl.requireRole(caller, Roles.RESPONSIBLE);
Long companyId = AccessControl.requireCompany(caller);
AccessControl.requireSameCompany(caller, driver.getCompanyId());   // dato de otra empresa → 403

// En el EJB: errores de negocio (se traducen solos, sin try/catch en el Resource)
throw ServiceException.validation("El volumen debe ser mayor que cero.");        // 400
throw ServiceException.notFound("Viaje no encontrado.");                         // 404
throw ServiceException.conflict("TRIP_ALREADY_STARTED", "El viaje ya inicio."); // 409
```

Convenciones:
- Los métodos de los servicios EJB reciben el usuario como **primer parámetro** (`AuthenticatedUser caller`) y vuelven a controlar rol y empresa.
- `@RolesAllowed` va en los **Resources**, **nunca en los EJBs** (WildFly lo validaría con su propio sistema y rechazaría todo).
- Las excepciones de negocio deben tener `@ApplicationException` para llegar intactas a los traductores.

---

## Cómo probar

### 1. Datos de prueba (solo Docker, nunca en una base compartida)

```powershell
powershell -ExecutionPolicy Bypass -File scripts/docker-start.ps1
$base = "http://localhost:8080/carga-uy/api"

# Usuarios (si ya existen, da 409: seguir igual)
Invoke-RestMethod -Method Post -Uri "$base/auth/signup" -ContentType 'application/json' -Body '{"nationalId":"11111111","email":"responsable@demo.carga.uy","password":"Demo1234"}'
Invoke-RestMethod -Method Post -Uri "$base/auth/signup" -ContentType 'application/json' -Body '{"nationalId":"22222222","email":"chofer@demo.carga.uy","password":"Demo1234"}'

# Rol, empresa, vehículo ATP 1234 y un viaje
Get-Content scripts/dev/seed-chofer-demo.sql | docker exec -i carga-db psql -U postgres -v ON_ERROR_STOP=1
```

### 2. Login (después de cargar los datos)

```powershell
$login = Invoke-RestMethod -Method Post -Uri "$base/auth/login" -ContentType 'application/json' -Body '{"email":"responsable@demo.carga.uy","password":"Demo1234"}'
$login.user          # debe tener roles RESPONSIBLE y un companyId
$h = @{ Authorization = "Bearer $($login.token)" }
```

> El token guarda los roles y la empresa **del momento del login**. Si se cargan datos después, volver a loguearse y rearmar `$h`.

### 3. Pruebas

```powershell
function Probar($bloque) {
  try { $r = & $bloque; "OK"; $r }
  catch { "Codigo: $($_.Exception.Response.StatusCode.value__)"; $_.ErrorDetails.Message }
}

# Listar → 200
Probar { Invoke-RestMethod -Uri "$base/empresa/vehiculos" -Headers $h }

# Crear → 201
$nuevo = @{ plate="sab 1234"; brand="Volvo"; model="FH"; weight=8200; capacity=25000;
            permit="P-001";