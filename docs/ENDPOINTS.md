# Endpoints de API Utilizables (`carga.uy`)

Prefijo base del backend Java EE (WildFly):
- **Desarrollo / Docker:** `http://localhost:8080/carga-uy/api`
- **Formato:** `application/json`
- **Autenticación:** Header `Authorization: Bearer <token>` emitido por `/api/auth/login` o `/api/auth/gubuy/exchange`.

---

## Información pública (`/api/public`) — CU-24 y CU-25

Contrato y reglas de privacidad: [`api/publico.md`](api/publico.md).

| Método | Ruta | Acceso | Descripción |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/public/companies/{registrationNumber}/permits` | Público | Devuelve solo la habilitación de la empresa consultada por RUT y el estado resumido de sus permisos. |
| `GET` | `/api/public/statistics?year=2026` | Público | Cifras nacionales y viajes por mes cerrado; suprime grupos con menos de cinco empresas, y en viajes también exige cinco vehículos y cinco choferes. |

Pantallas sin login: `publico.html` y `permisos.html`, enlazadas desde `index.html`.

---

## Monitoreo de viajes (`/api/monitoring/trips`) — CU-22

Contrato: [`api/monitoreo.md`](api/monitoreo.md).

| Método | Ruta | Rol | Descripción |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/monitoring/trips?status=&companyId=&from=&to=&page=0&size=20` | `OFFICIAL` | Lista paginada de todas las empresas, con filtros en SQL y viajes en curso primero. |
| `GET` | `/api/monitoring/trips/{id}` | `OFFICIAL` | Guía, eventos, pesajes, última posición y casos del viaje. |

Pantalla: `frontoffice/funcionarios/monitoreo.html`. La pantalla administrativa de nodos (`backoffice/administradores/nodos.html`) y su contrato de consumo provisional se documentan en [`api/nodos-backoffice.md`](api/nodos-backoffice.md); **la API N2 aún no está implementada en esta base**.

## Fiscalización de vehículos (`/api/inspection/vehicles`) — CU-21

Contrato: [`api/inspection-vehicles.md`](api/inspection-vehicles.md).

| Método | Ruta | Rol | Descripción |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/inspection/vehicles?companyId=&sort=company:asc` | `OFFICIAL` | Lista vehículos de todas las empresas (o filtra una empresa), con estado derivado del período del permiso, vigencia de ITV y casos abiertos. |

Pantalla: `frontoffice/funcionarios/fiscalizacion.html`.

---

## 1. Salud del Sistema

| Método | Ruta | Autenticación / Rol | Descripción |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/health` | Público | Verifica el estado del servicio web, el contenedor EJB y la conectividad con PostgreSQL (`UP` / `DEGRADED`). |

---

## 2. Autenticación y Sesión (`/api/auth`)

Documentación detallada en [`auth.md`](auth.md).

| Método | Ruta | Rol requerido | Descripción |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/auth/signup` | Público | Registra una nueva cuenta ciudadana (`nationalId`, `email`, `password`). El usuario se crea activo y sin roles (`roles: []`). |
| `POST` | `/api/auth/login` | Público | Autentica con `{ "email", "password" }`. Devuelve `{ "authenticated": true, "token", "expiresIn", "user" }`. Si la cuenta está desactivada devuelve `401 ACCOUNT_DISABLED`. |
| `GET` | `/api/auth/me` | Autenticado (cualquier rol) | Valida el JWT actual contra la base de datos y devuelve el perfil vigente (`id`, `nationalId`, `email`, `roles`, `companyId`, `authProvider`). Si el usuario fue desactivado devuelve `401 ACCOUNT_DISABLED`. |
| `GET` | `/api/auth/gubuy/login` | Público | Inicia el ingreso con Keycloak (CU-01, reemplaza a gub.uy; `?client=web` o `?client=app`). Genera un `state` de un solo uso (vence a los 10 min), lo guarda en el servidor y en la cookie HttpOnly `cargauy_gubuy_state` (SameSite=Lax) y redirige al endpoint de autorización que da el discovery de `OIDC_ISSUER`. Si el proveedor no está configurado o no responde, redirige con el error (`?reason=gubuy` o `cargauy://login?error=failed`). |
| `GET` | `/api/auth/gubuy/callback` | Público | Recibe `code` y `state` de Keycloak. Si el `state` no fue emitido por el servidor, venció, ya se usó o no coincide con la cookie: `400`. Si es válido, vincula o crea el usuario por la cédula del claim `numero_documento` (sin roles, como el signup) y redirige con un **código de un solo uso**, nunca con el JWT: web `/carga-uy/?gubuyCode=...`, app `cargauy://login?code=...`. Los errores redirigen sin detalle (`?reason=gubuy` / `?reason=disabled`, o `cargauy://login?error=...&message=...`). |
| `POST` | `/api/auth/gubuy/exchange` | Público | Canjea el código del callback (`{ "code": "..." }`, vence al minuto, un solo uso) por la misma respuesta que `/api/auth/login` (`token`, `user`). Código inválido o vencido: `401`. |

---

## 3. Administración de Usuarios y Auditoría (`/api/admin`) — Backoffice (`U2`, `U3`, `U6`)

Documentación detallada en [`api/usuarios.md`](api/usuarios.md).

| Método | Ruta | Rol requerido | Descripción |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/admin/usuarios` | `ADMINISTRATOR` | Lista usuarios del sistema. Soporta filtros opcionales `?q=texto`, `?role=ROL` y `?active=true\|false`. |
| `GET` | `/api/admin/usuarios/{id}` | `ADMINISTRATOR` | Obtiene el detalle de un usuario por su identificador. |
| `POST` | `/api/admin/usuarios` | `ADMINISTRATOR` | Da de alta un usuario interno desde el backoffice (`nationalId`, `email`, `password`, `roles`: `ADMINISTRATOR`, `AUTHORITY` u `OFFICIAL`). Registra evento `USER_CREATED` en auditoría. |
| `PUT` | `/api/admin/usuarios/{id}/estado` | `ADMINISTRATOR` | Activa o desactiva una cuenta (`{ "active": true\|false }`). Impide auto-desactivación (`SELF_MODIFICATION_NOT_ALLOWED`) y dejar el sistema sin administradores (`LAST_ADMINISTRATOR`). |
| `PUT` | `/api/admin/usuarios/{id}/roles/{role}` | `ADMINISTRATOR` | Asigna un rol interno (`ADMINISTRATOR`, `AUTHORITY` u `OFFICIAL`). `RESPONSIBLE` y `DRIVER` se asignan en los flujos de empresa. |
| `DELETE` | `/api/admin/usuarios/{id}/roles/{role}` | `ADMINISTRATOR` | Quita un rol a un usuario de forma idempotente y registra auditoría (`ROLE_REMOVED`). |
| `GET` | `/api/admin/auditoria` | `ADMINISTRATOR` | Consulta la bitácora de auditoría (`audit_log`). Soporta filtros `?action=`, `?entityType=` y `?q=`. |
| `GET` | `/api/admin/inspection-parameters` | `ADMINISTRATOR` | Lista los parámetros de fiscalización (`OVERWEIGHT_TOLERANCE_KG` `0..45000 kg` y `ROUTE_DEVIATION_TOLERANCE_KM` `0..571 km`) con su valor vigente e historial de versiones (`validFrom`, `validUntil`, `previousValue`, `changedByEmail`) (CU-18a). |
| `GET` | `/api/admin/inspection-parameters/{key}` | `ADMINISTRATOR` | Obtiene el valor vigente, metadatos de rango e historial de cambios de un parámetro de fiscalización específico (CU-18a). |
| `PUT` | `/api/admin/inspection-parameters/{key}` | `ADMINISTRATOR` | Actualiza el umbral de un parámetro (`{ "value": <number> }`), cerrando la vigencia anterior (`valid_until`), abriendo una nueva versión (`valid_from`) y registrando el cambio en `audit_log` (`PARAMETER_UPDATED`) (CU-18a). |

---

## 4. Solicitudes de Empresa y Padrón (`/api/company-applications`) — (`U4`, `U5`, `B7`)

Documentación detallada en [`api/empresas.md`](api/empresas.md).

| Método | Ruta | Rol requerido | Descripción |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/company-applications` | Autenticado | Envía una solicitud de alta de empresa (CU-11: `rut`, `legalName`, `commercialName` opcional, `address`). Estado inicial: `PENDING`. |
| `GET` | `/api/company-applications/mine` | Autenticado | Lista las solicitudes de empresa presentadas por el usuario autenticado (con estado y motivo de rechazo si aplica). |
| `GET` | `/api/company-applications` | `OFFICIAL` | Lista solicitudes de alta de empresa (todas o filtradas por `?status=PENDING\|APPROVED\|REJECTED`). |
| `GET` | `/api/company-applications/companies` | `OFFICIAL` | Lista todas las empresas, activas y dadas de baja, con su responsable (CU-20). |
| `POST` | `/api/company-applications/companies` | `OFFICIAL` | Alta directa de una empresa activa con su responsable por cédula (CU-20 2.A). |
| `PUT` | `/api/company-applications/companies/{id}` | `OFFICIAL` | Modifica razón social, nombre comercial y dirección; el RUT no cambia (CU-20 2.B). |
| `POST` | `/api/company-applications/companies/{id}/deactivate` | `OFFICIAL` | Baja lógica con motivo; bloqueada si tiene viajes sin terminar (CU-20 2.C). |
| `GET` | `/api/company-applications/companies/{id}/inspection-cases` | `OFFICIAL` | Casos de fiscalización de la empresa (CU-20 2.D). |
| `PUT` | `/api/company-applications/{id}/review` | `OFFICIAL` | Resuelve una solicitud (`{ "status": "APPROVED" }` o `{ "status": "REJECTED", "rejectionReason": "..." }`), creando la empresa, membresía y rol `RESPONSIBLE` al aprobar, y registrando auditoría. |
| `POST` | `/api/company-applications/drivers/link` | `RESPONSIBLE` | Ruta alternativa compatible para vincular un chofer por documento (`{ "document": "..." }`). |
| `DELETE` | `/api/company-applications/drivers/{driverId}` | `RESPONSIBLE` | Ruta alternativa compatible para desvincular un chofer de la empresa. |

---

## 5. Gestión de Empresa: Flota, Viajes y Choferes (`/api/empresa`) — (`B2`, `B3`, `B4`, `B7`, `W11`)

Documentación detallada en [`api/vehicle.md`](api/vehicle.md), [`api/trips.md`](api/trips.md) y [`api/empresas.md`](api/empresas.md).

| Método | Ruta | Rol requerido | Descripción |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/empresa/vehiculos` | `RESPONSIBLE` | Lista la flota de vehículos perteneciente a la empresa del responsable autenticado. |
| `POST` | `/api/empresa/vehiculos` | `RESPONSIBLE` | Crea un vehículo en la empresa (`plate`, `brand`, `model`, `weight`, `capacity`, `permit`, `permitStartOn`, `permitExpiresOn`, `itvExpiresOn`). |
| `PUT` | `/api/empresa/vehiculos/{id}` | `RESPONSIBLE` | Actualiza los datos y vencimientos de un vehículo de la empresa. |
| `DELETE` | `/api/empresa/vehiculos/{id}` | `RESPONSIBLE` | Elimina un vehículo de la empresa (devuelve `409 Conflict` si posee viajes asociados). |
| `GET` | `/api/empresa/choferes` | `RESPONSIBLE` | Lista los choferes activos vinculados a la empresa (`id`, `name`, `email`, `nationalId`, `active`). |
| `POST` | `/api/empresa/choferes` | `RESPONSIBLE` | Vincula un chofer registrado a la empresa por cédula (`{ "nationalId": "..." }` o `{ "document": "..." }`), asigna el rol `DRIVER` y registra auditoría (`LINK_DRIVER`). |
| `DELETE` | `/api/empresa/choferes/{driverId}` | `RESPONSIBLE` | Desvincula un chofer de la empresa si no tiene viajes sin terminar (`409 DRIVER_HAS_ACTIVE_TRIPS`). |
| `GET` | `/api/empresa/viajes` | `RESPONSIBLE` | Lista todos los viajes de la empresa con su guía, vehículo, chofer y estado actual. |
| `POST` | `/api/empresa/viajes` | `RESPONSIBLE` | Crea una guía de carga y asigna el viaje validando vigencia de permiso/ITV, capacidad del vehículo y disponibilidad de chofer/vehículo. |
| `GET` | `/api/empresa/viajes/{id}/events` | `RESPONSIBLE` | Lista los eventos reportados en ruta para un viaje de la empresa (`TRIP_START`, `INCIDENT`, `TRIP_END`). Alias: `/api/empresa/viajes/{id}/eventos`. |

---

## 6. Operación Móvil del Chofer (`/api/chofer`) — (`B5`, `B6`)

Documentación detallada en [`api/chofer.md`](api/chofer.md).

| Método | Ruta | Rol requerido | Descripción |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/chofer/viaje-asignado` | `DRIVER` | Devuelve el viaje activo (`ASSIGNED` o `IN_PROGRESS`) del chofer autenticado, o `204 No Content` si no tiene viaje pendiente. |
| `POST` | `/api/chofer/eventos` | `DRIVER` | Recibe un lote idempotente de eventos offline/online (`TRIP_START`, `INCIDENT`, `TRIP_END`) con UUID generado por el móvil. |

---

## 7. Casos de Fiscalización (`/api/inspection-cases`) — (`F0`, `CU-08`, `CU-09`, `CU-10`, `CU-23`)

| Método | Ruta | Rol requerido | Descripción |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/inspection-cases` | `OFFICIAL`, `AUTHORITY`, `RESPONSIBLE` | Lista casos de fiscalización (`?status=`, `?caseType=`, `?vehicleId=`) filtrados en JPQL. `OFFICIAL` y `AUTHORITY` consultan todos; `RESPONSIBLE` solo los de su empresa. |
| `GET` | `/api/inspection-cases/{id}` | `OFFICIAL`, `AUTHORITY`, `RESPONSIBLE` | Obtiene el detalle de un caso de fiscalización incluyendo la evidencia de origen (`weighing`, `trackingPosition` o `tripEvent`), el vehículo, la empresa, el viaje, la resolución (`resolution`, si la hay) y su pista de acciones inmutable (`inspection_case_action`). |
| `POST` | `/api/inspection-cases` | `OFFICIAL`, `AUTHORITY` | Registra un caso de fiscalización de forma idempotente (`dedupKey`) junto con su acción inicial `CASE_DETECTED` en `inspection_case_action`. |
| `POST` | `/api/inspection-cases/{id}/confirm` | `OFFICIAL` | Confirma el caso como infracción (`CONFIRMED`), guarda `inspection_resolution` (funcionario, motivo opcional de hasta 1000 caracteres y fecha) y registra la acción `CASE_CONFIRMED` en `inspection_case_action`. Si ya fue resuelto devuelve `409 CASE_ALREADY_RESOLVED`. |
| `POST` | `/api/inspection-cases/{id}/dismiss` | `OFFICIAL` | Desestima el caso de fiscalización (`DISMISSED`), guarda `inspection_resolution` (funcionario, motivo opcional de hasta 1000 caracteres y fecha) y registra la acción `CASE_DISMISSED` en `inspection_case_action`. Si ya fue resuelto devuelve `409 CASE_ALREADY_RESOLVED`. |
| `POST` | `/api/inspection-cases/evaluate` | `OFFICIAL`, `AUTHORITY`, `ADMINISTRATOR` | Ejecuta el motor de detección automática (`CU-08`, `CU-09`, `CU-10`) sobre todos los pesajes, posiciones de tracking y eventos de viaje registrados, de forma idempotente, devolviendo la lista de casos detectados (`InspectionCaseDto[]`). |
| `POST` | `/api/inspection-cases/evaluate/weighing/{id}` | `OFFICIAL`, `AUTHORITY`, `ADMINISTRATOR` | Evalúa las reglas `CU-08`, `CU-09` y `CU-10` para un registro de pesaje (`weighing`) específico y devuelve la lista de casos detectados. |
| `POST` | `/api/inspection-cases/evaluate/tracking/{id}` | `OFFICIAL`, `AUTHORITY`, `ADMINISTRATOR` | Evalúa las reglas `CU-09` y `CU-10` para un registro de telemetría GPS (`tracking_position`) específico y devuelve la lista de casos detectados. |

---

## 8. Servicios Mock Externos (`mocks` — Puerto `8081`)

| Método | Ruta | Descripción |
| :--- | :--- | :--- |
| `GET` | `http://localhost:8081/health` | Estado de los servicios mock (`balanza`, `tracking`, `pdi`). |
| `GET` / `POST` | `http://localhost:8081/balanza/*` | Simulación de pesaje en balanzas de ruta. |
| `GET` / `POST` | `http://localhost:8081/tracking/*` | Simulación de telemetría GPS de vehículos. |
| `GET` / `POST` | `http://localhost:8081/pdi/*` | Simulación de consultas a la Plataforma de Interoperabilidad (PDI / DGI / SUCIVE / DNIC). |
