# API de Empresas, Solicitudes y Choferes (`U4`, `U5`, `B7`, CU-11, CU-12, CU-20)

Todos los endpoints están bajo `/carga-uy/api` y requieren `Authorization: Bearer <token>` con cuenta activa (`active = true`).

## 1. Solicitudes de alta de empresa (`U4`)

### `POST /api/company-applications` (CU-11 Agregar empresa)
Registra una nueva solicitud de alta de empresa para el ciudadano autenticado. La empresa recién se crea cuando un funcionario aprueba la solicitud (CU-12).

- **Rol requerido:** Cualquier usuario autenticado.
- **Request (`201 Created`):**
```json
{
  "rut": "210123450019",
  "legalName": "Logística del Este S.A.",
  "commercialName": "LogiEste",
  "address": "Ruta 8 Km 24, Barros Blancos"
}
```
- `commercialName` es opcional: si no se envía, se usa `legalName`.
- **Response:** la solicitud creada, con el mismo formato que `GET /api/company-applications` (ver abajo).
- **Errores:**
  - `400 Bad Request` (`VALIDATION_ERROR`): falta RUT, razón social o domicilio (también con el cuerpo vacío).
  - `409 Conflict` (`ALREADY_IN_COMPANY`): el solicitante ya pertenece a una empresa.
  - `409 Conflict` (`PENDING_APPLICATION_EXISTS`): el solicitante ya posee una solicitud pendiente.
  - `409 Conflict` (`ACTIVE_RUT_EXISTS`): ya existe una solicitud pendiente o aprobada, o una empresa, con el RUT indicado. Una solicitud rechazada libera el RUT.

### `GET /api/company-applications/mine`
Devuelve las solicitudes presentadas por el usuario autenticado, ordenadas por fecha descendente.

- **Rol requerido:** Cualquier usuario autenticado.

### `GET /api/company-applications`
Lista las solicitudes de alta de empresa para revisión administrativa (CU-12, pasos 3 a 5). La pantalla del funcionario la pide con `?status=PENDING`.

- **Rol requerido:** `OFFICIAL`.
- **Query opcional:** `?status=PENDING|APPROVED|REJECTED`. Sin filtro devuelve todas.
- **Response (`200 OK`):**
```json
[
  {
    "id": 18,
    "rut": "219988770011",
    "legalName": "Transportes UI SA",
    "commercialName": "Transportes UI SA",
    "address": "Ruta 1 Km 10",
    "status": "PENDING",
    "applicantUserId": 32,
    "applicantEmail": "ciudadano@mail.com",
    "applicantNationalId": "12345678",
    "createdAt": 1794262800.000000000,
    "rejectionReason": null,
    "resolvedAt": null
  }
]
```


### `PUT /api/company-applications/{id}/review` (CU-12 Aprobar empresa)
Resuelve una solicitud en estado `PENDING` (`APPROVED` o `REJECTED`).
Al aprobar (`APPROVED`), en una única transacción:
1. Actualiza la solicitud a `ACCEPTED` en base de datos (expuesta como `APPROVED` en la API) y registra `resolved_at` y `reviewed_by_user_id`.
2. Crea el registro en `company`.
3. Crea la membresía del solicitante en `company_membership`.
4. Asigna el rol `RESPONSIBLE` al solicitante en `app_user_role`.
5. Registra el evento `APPROVE_COMPANY_APPLICATION` en `audit_log`.

- **Rol requerido:** `OFFICIAL`.
- **Request (`200 OK`):**
```json
{
  "status": "REJECTED",
  "rejectionReason": "El número de RUT no coincide con la constancia de DGI."
}
```
- **Errores:**
  - `400 Bad Request` (`INVALID_STATUS` / `REASON_REQUIRED`): estado inválido o rechazo sin motivo.
  - `409 Conflict` (`APPLICATION_ALREADY_PROCESSED`): la solicitud ya fue procesada previamente (CU-12 FA3).
  - `409 Conflict` (`ALREADY_IN_COMPANY`): el solicitante pasó a pertenecer a una empresa mientras la solicitud estaba pendiente; la solicitud sigue `PENDING` y el funcionario puede rechazarla (CU-12 FA4).
  - `409 Conflict` (`ACTIVE_RUT_EXISTS`): ya existe una empresa con el RUT de la solicitud.

Al rechazar, la solicitud se conserva con el motivo (no se borra) y el ciudadano lo ve en `GET /api/company-applications/mine`.

---

## 2. Gestión de empresas del funcionario (CU-20)

Todos requieren rol `OFFICIAL` y quedan registrados en `audit_log` con `entity_type = 'COMPANY'`.

### `GET /api/company-applications/companies` (CU-20 paso 2)
Lista todas las empresas, activas y dadas de baja, de la más nueva a la más vieja.

- **Response (`200 OK`):**
```json
[
  {
    "id": 13,
    "rut": "336397500001",
    "legalName": "Transportes del Sur SA",
    "commercialName": "Del Sur",
    "address": "Av. Italia 2",
    "active": true,
    "applicationId": null,
    "createdAt": 1794264012.249,
    "responsibleEmail": "responsable@mail.com",
    "responsibleNationalId": "12345678"
  }
]
```
`applicationId` es `null` cuando la empresa se creó por alta directa. `createdAt` viene en segundos desde epoch, como el resto de los `OffsetDateTime`. `registrationNumber` y `tradeName` se mantienen como alias de `rut` y `commercialName`.

### `POST /api/company-applications/companies` (CU-20 2.A Alta directa)
Crea la empresa activa sin pasar por una solicitud. En la misma transacción crea la membresía del responsable, le asigna el rol `RESPONSIBLE` y audita `CREATE_COMPANY`.

- **Request:** `commercialName` es opcional (si falta, se usa la razón social).
```json
{
  "rut": "219876500017",
  "legalName": "Transportes del Sur SA",
  "commercialName": "Del Sur",
  "address": "Bulevar Artigas 100",
  "responsibleNationalId": "12345678"
}
```
- **Response (`201 Created`):** `{ "id": 13 }`
- **Errores:**
  - `400 Bad Request` (`VALIDATION_ERROR`): falta un dato obligatorio (2.A.5.a).
  - `409 Conflict` (`ACTIVE_RUT_EXISTS`): el RUT ya es de una empresa o de una solicitud pendiente o aprobada (2.A.5.b).
  - `404 Not Found` (`RESPONSIBLE_NOT_FOUND`): no hay un usuario registrado con esa cédula (2.A.5.c).
  - `409 Conflict` (`ALREADY_IN_COMPANY`): el usuario ya pertenece a una empresa (2.A.5.c).

### `PUT /api/company-applications/companies/{id}` (CU-20 2.B Modificar)
Modifica razón social, nombre comercial y dirección. El RUT no se modifica. Audita `UPDATE_COMPANY` con los valores anteriores y nuevos.

- **Request:**
```json
{ "legalName": "Transportes del Sur SA", "commercialName": "Del Sur", "address": "Bulevar Artigas 200" }
```
- **Response:** `204 No Content`.
- **Errores:** `400` (`VALIDATION_ERROR`, 2.B.4.a), `404` (`COMPANY_NOT_FOUND`).

### `POST /api/company-applications/companies/{id}/deactivate` (CU-20 2.C Baja lógica)
Pone `company.active = false`. La empresa conserva su historial, deja de figurar como habilitada en la información pública y no puede registrar viajes nuevos (`POST /api/empresa/viajes` responde `409 COMPANY_INACTIVE`). No hay reactivación. Audita `DEACTIVATE_COMPANY` con el motivo.

- **Request:** `{ "reason": "Cese de actividad" }` (obligatorio).
- **Response:** `204 No Content`.
- **Errores:**
  - `400 Bad Request` (`VALIDATION_ERROR`): falta el motivo.
  - `404 Not Found` (`COMPANY_NOT_FOUND`).
  - `409 Conflict` (`COMPANY_HAS_ACTIVE_TRIPS`): tiene viajes sin evento `TRIP_END` (2.C.3.a).
  - `409 Conflict` (`COMPANY_ALREADY_INACTIVE`): ya estaba dada de baja (2.C.3.b).

### `GET /api/company-applications/companies/{id}/inspection-cases` (CU-20 2.D Ver fiscalización)
Casos de fiscalización de los vehículos de la empresa, del más reciente al más antiguo, con el mismo formato que `GET /api/inspection-cases` (`caseType`, `status`, `licensePlate`, `tripId`, `originatedAt`, `actions`).

- **Errores:** `404` (`COMPANY_NOT_FOUND`).

---

## 3. Vinculación y desvinculación de choferes (`U5`, `B7` y `W11`)

### `GET /api/empresa/choferes`
Lista los choferes activos vinculados a la empresa del responsable autenticado.

- **Rol requerido:** `RESPONSIBLE`.
- **Response (`200 OK`):**
```json
[
  {
    "id": 2,
    "name": "chofer@demo.carga.uy",
    "email": "chofer@demo.carga.uy",
    "nationalId": "23456789",
    "active": true
  }
]
```

### `POST /api/empresa/choferes`
Vincula un usuario registrado como chofer de la empresa del responsable autenticado, crea su membresía en `company_membership`, le otorga el rol `DRIVER` en `app_user_role` y registra `LINK_DRIVER` en `audit_log`.

- **Rol requerido:** `RESPONSIBLE`.
- **Request (`204 No Content`):**
```json
{
  "nationalId": "34567890"
}
```
*(También acepta `"document"` como alias compatible, y la ruta alternativa `POST /api/company-applications/drivers/link`).*
- **Errores:**
  - `404 Not Found` (`DRIVER_NOT_FOUND`): no existe un usuario registrado con esa cédula.
  - `409 Conflict` (`DRIVER_ALREADY_ASSIGNED`): el usuario ya pertenece a una empresa.

### `DELETE /api/empresa/choferes/{driverId}`
Desvincula al chofer de la empresa (elimina su membresía en `company_membership`), remueve el rol `DRIVER` en `app_user_role` y registra `UNLINK_DRIVER` en `audit_log`.

- **Rol requerido:** `RESPONSIBLE`.
- **Response:** `204 No Content` *(también disponible en `DELETE /api/company-applications/drivers/{driverId}`)*.
- **Errores:**
  - `404 Not Found` (`DRIVER_NOT_LINKED`): el chofer no pertenece a la empresa del responsable.
  - `409 Conflict` (`SELF_UNLINK_NOT_ALLOWED`): el responsable no puede desvincularse a sí mismo.
  - `409 Conflict` (`DRIVER_HAS_ACTIVE_TRIPS`): el chofer tiene viajes sin terminar.
