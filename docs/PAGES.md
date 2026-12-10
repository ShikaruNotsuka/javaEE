# Páginas y Accesos Web (`carga.uy`)

Listado de todas las páginas web y consolas accesibles al levantar la plataforma en Docker (`powershell -ExecutionPolicy Bypass -File scripts/docker-start.ps1`).

---

## 1. Frontoffice Web (`http://localhost:8080/carga-uy/`)

Sesión almacenada en `sessionStorage` bajo el ámbito `frontoffice` (`carga.uy:/carga-uy/:session`). Soporta login con correo/contraseña, Keycloak (CU-01, reemplaza a gub.uy) y modo **Datos de prueba** (sin conexión).

| Página | URL | Rol requerido | Descripción |
| :--- | :--- | :--- | :--- |
| **Ingreso y Registro (Frontoffice)** | `http://localhost:8080/carga-uy/` | Público | Inicio de sesión ciudadano/empresarial, registro de cuenta nueva, ingreso con Keycloak y acceso rápido con datos de prueba por rol. |
| **Vehículos de la Empresa** | `http://localhost:8080/carga-uy/vehiculos.html` | `RESPONSIBLE` | Alta, edición, baja y control de vencimientos (ITV y permiso de circulación) de la flota de la empresa. |
| **Viajes de la Empresa** | `http://localhost:8080/carga-uy/viajes.html` | `RESPONSIBLE` | Listado de viajes asignados, en curso y finalizados de la empresa con acceso al detalle de cada viaje. |
| **Detalle del Viaje y Eventos (`B7`)** | `http://localhost:8080/carga-uy/detalle-viaje.html?id=2` | `RESPONSIBLE` | Detalle de la guía, vehículo, chofer y línea de tiempo cronológica de eventos sincronizados por el chofer (`TRIP_START`, `PARTIAL_LOAD`, `PARTIAL_UNLOAD`, `INCIDENT`, `TRIP_END`). |
| **Nueva Guía y Asignación** | `http://localhost:8080/carga-uy/nueva-guia.html` | `RESPONSIBLE` | Creación de guía de carga y asignación de vehículo y chofer disponible. |
| **Choferes de la Empresa (`W11`)** | `http://localhost:8080/carga-uy/choferes.html` | `RESPONSIBLE` | Listado de choferes de la empresa, vinculación por cédula de identidad y desvinculación controlada. |
| **Solicitudes y Gestión de Empresas** | `http://localhost:8080/carga-uy/frontoffice/funcionarios/index.html` | `OFFICIAL` | Bandeja de solicitudes de alta de empresa (CU-12: aprobar / rechazar con motivo) y gestión de empresas (CU-20: alta directa, modificar, dar de baja con motivo y ver fiscalización). |
| **Agregar empresa (CU-11)** | `http://localhost:8080/carga-uy/frontoffice/ciudadanos/mi-empresa.html` | Ciudadano sin rol (`roles: []`) | Formulario para presentar solicitud de alta de empresa (`U4`) y seguimiento de estado / motivo de rechazo. |

---

## 2. Backoffice Interno (`http://localhost:8080/carga-uy/backoffice/`)

Sesión **aislada** en `sessionStorage` bajo el ámbito `backoffice` (`carga.uy:/carga-uy/:backoffice-session`). Solo acepta usuarios con rol `ADMINISTRATOR` o `AUTHORITY` (sin registro público ni `gub.uy` ciudadano).

| Página | URL | Rol requerido | Descripción |
| :--- | :--- | :--- | :--- |
| **Login Interno (Backoffice `W12`)** | `http://localhost:8080/carga-uy/backoffice/` | Público (restringido a roles internos) | Autenticación exclusiva para personal de administración y autoridades, con selectores de prueba para `ADMINISTRATOR` y `AUTHORITY`. |
| **Gestión de Usuarios y Roles (`U2`/`U3`)** | `http://localhost:8080/carga-uy/backoffice/administradores/index.html` | `ADMINISTRATOR` | Alta de usuarios internos, activación/desactivación de cuentas y asignación/quita de roles (`ADMINISTRATOR`, `AUTHORITY`, `OFFICIAL`). |
| **Bitácora de Auditoría (`U6`)** | `http://localhost:8080/carga-uy/backoffice/administradores/auditoria.html` | `ADMINISTRATOR` | Consulta y filtrado de eventos auditados (`USER_CREATED`, `ROLE_ASSIGNED`, `APPROVE_COMPANY_APPLICATION`, `LINK_DRIVER`, etc.). |
| **Panel de Autoridades** | `http://localhost:8080/carga-uy/backoffice/autoridades/index.html` | `AUTHORITY` | Acceso institucional de autoridades para supervisión y monitoreo del transporte nacional de cargas. |

---

## 3. Credenciales Semilla (Base de Datos Local / Docker)

Todas las cuentas semilla utilizan la contraseña **`Demo1234`**:

| Rol | Correo electrónico | Cédula | Portal de ingreso |
| :--- | :--- | :--- | :--- |
| **Responsable de empresa (`RESPONSIBLE`)** | `responsable@demo.carga.uy` | `12345678` | Frontoffice (`/carga-uy/`) |
| **Funcionario (`OFFICIAL`)** | `funcionario@demo.carga.uy` | `56789012` | Frontoffice (`/carga-uy/`) |
| **Ciudadano disponible para vincular como chofer** | `chofer.libre@demo.carga.uy` | `34567890` | Frontoffice (`/carga-uy/`) / Cédula para vincular en `choferes.html` |
| **Chofer vinculado a Empresa Demo (`DRIVER`)** | `chofer@demo.carga.uy` | `23456789` | App Móvil (`carga-mobile`) |
| **Chofer de otra empresa (`DRIVER`)** | `chofer.otra@demo.carga.uy` | `45678901` | App Móvil (`carga-mobile`) |
| **Administrador (`ADMINISTRATOR`)** | `admin@demo.carga.uy` | `67890123` | Backoffice (`/carga-uy/backoffice/`) |
| **Autoridad (`AUTHORITY`)** | `autoridad@demo.carga.uy` | `78901234` | Backoffice (`/carga-uy/backoffice/`) |

---

## 4. Servicios Mock y Herramientas de Infraestructura

| Servicio | URL | Credenciales / Notas |
| :--- | :--- | :--- |
| **Panel Web de Mocks (Balanza / Tracking / PDI)** | `http://localhost:8081/` | Sin autenticación (`/balanza`, `/tracking`, `/pdi`, `/health`) |
| **Health Check API Principal** | `http://localhost:8080/carga-uy/api/health` | JSON con estado de Web, EJB y PostgreSQL |
| **Consola de Administración WildFly** | `http://127.0.0.1:9990/` | Definidas en `.env` (`WILDFLY_ADMIN_USER` / `WILDFLY_ADMIN_PASSWORD`) |
| **RabbitMQ Management UI** | `http://localhost:15672/` | `admin` / `admin` (o valores en `.env`) |
| **PostgreSQL (`carga-db`)** | `localhost:5432` | `postgres` / `postgres` — Base de datos: `carga_uy` |
