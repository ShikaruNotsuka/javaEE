# Semana 3 (martes 27/10 – miércoles 4/11) — Usuarios, roles y habilitaciones

## Cómo terminó la semana 2

- ✅ Flujo de la **empresa** de punta a punta: vehículos, guía y asignación desde la web; el chofer ve el viaje en la app y la web muestra el estado (PRs #18, #19, #23, #29).
- ✅ App al día con Android Studio (Gradle 9.1, #24 y #28) y entidades unificadas (#27).
- ❌ **Login con gub.uy:** no hay backend (G0 a G2). Por recomendación del profesor, **queda en pausa** esta semana.
- ❌ **Modelo de fiscalización** (D3), ADR de mensajería (B9) y eventos de un viaje (B7): sin empezar.

## Objetivo

Implementar la **cadena de habilitación de usuarios**, como recomendó el profesor:

```text
Primer administrador (script, sin registro público)
  └─► Administrador ──► da de alta funcionarios (y autoridades) y gestiona roles
Usuario crea su cuenta ──► envía una solicitud de empresa
  └─► Funcionario ──► aprueba o rechaza
        └─ al aprobar: se crea la empresa y el usuario queda como responsable
Responsable ──► vincula choferes (rol DRIVER) ──► el chofer ve sus viajes en la app
Cada alta, aprobación, rechazo, vinculación o baja queda en una auditoría de solo agregado
```

Base: `CargaUY_Roles_y_Permisos_Grupo.pdf` (reglas de asignación y casos mínimos de prueba) y el modelo actual (`app_role`, `app_user_role`, `company_application`, `company`, `company_membership`).

## Acuerdos de esta semana

- **Alta de empresa:** solicitud del usuario + aprobación de un funcionario (tabla `company_application`).
- **Choferes:** los vincula el **responsable** de su empresa, por cédula de un usuario ya registrado.
- **Un solo responsable por empresa**, y cada usuario pertenece a una sola empresa (ya lo exige `company_membership`).
- **Autoridad:** el administrador puede crear usuarios con ese rol. Lo que la letra le da a la autoridad (consultar indicadores y exportar reportes desde el backoffice) queda para más adelante: por ahora entra y no tiene opciones.
- **Nadie se autoasigna roles:** el signup crea la cuenta **sin roles**. Los roles los da un administrador, un funcionario (al aprobar una empresa) o el responsable (choferes).
- **El servidor decide:** cada operación valida rol, cuenta activa y empresa en el EJB. Ocultar menús en la web no alcanza.
- **Nombres en inglés** (decisión del equipo): clases, variables y campos del JSON en inglés. Las rutas siguen el estilo actual (`/api/empresa/...`).

## Asignación

| Persona | Rol | Tareas nuevas | Puntos |
|---|---|---|---|
| Nicolás Hernández | Back | U0 contrato · U1 primer administrador · U2 API del administrador · U3 revocación · U3b tests | 7 |
| Dámaso | Back | U4 contrato y solicitudes de empresa · U5 choferes de la empresa · U6 auditoría en los servicios | 7 |
| Mateo | Web + BD | D4 migración y entidades · D5 datos de prueba · W8 backoffice del administrador | 7 |
| Lucas | Web | W9 pantalla del funcionario · W10 "Registrar mi empresa" · W13 consulta de la auditoría | 7 |
| Nicolás Correa | Web + Revisión | W12 login y estructura por rol · W11 choferes del responsable · Q3 revisión de las APIs, prueba de punta a punta y guía | 7 |
| Juan | Móvil + Pruebas | M15 mensajes de acceso en la app · M16 revalidar el acceso · Q1 tests de autorización | 7 |

Además, **cada brief tiene una sección "Pendiente de semanas anteriores"** para cerrar lo que quedó abierto. La semana tiene 9 días, así que hay margen para hacerlo.

## Tareas y responsables

### Tareas nuevas

| Código | Tarea | Responsable | Puntos | Fecha límite |
|---|---|---|---|---|
| U0 | Contrato `docs/api/usuarios.md` | Nicolás Hernández | (en U2) | día 1 |
| U1 | Primer administrador sin registro público | Nicolás Hernández | 1 | |
| U2 | API del administrador: funcionarios, autoridades, roles, activar y desactivar | Nicolás Hernández | 3 | |
| U3 | Revocación efectiva: el filtro revisa cuenta activa y roles en la base | Nicolás Hernández | 2 | |
| U3b | Tests de U2 y U3 | Nicolás Hernández | 1 | |
| U4 | Contrato `docs/api/empresas.md` y solicitudes de empresa (enviar, aprobar, rechazar) | Dámaso | 3 | contrato el día 1 |
| U5 | Choferes de la empresa: vincular y desvincular | Dámaso | 2 | |
| U6 | Auditoría en los servicios y endpoint de consulta | Dámaso | 2 | |
| D4 | Migración y entidades: motivo de rechazo y tabla de auditoría | Mateo | 2 | ⚠️ mergeado el mié 28/10 |
| D5 | Datos de prueba con todos los roles | Mateo | 2 | |
| W8 | Backoffice del administrador | Mateo | 3 | ⚠️ PR el lun 2/11 |
| W9 | Pantalla del funcionario: solicitudes y empresas | Lucas | 3 | |
| W10 | "Registrar mi empresa": solicitud y estado | Lucas | 2 | |
| W13 | Consulta de la auditoría en el backoffice | Lucas | 2 | |
| W12 | Login del backoffice y menú por rol | Nicolás Correa | 2 | primero de la semana |
| W11 | Choferes del responsable (web) | Nicolás Correa | 2 | |
| Q3 | Revisión de las APIs, prueba de punta a punta y guía de la semana 3 | Nicolás Correa | 3 | guía antes de la demo del 4/11 |
| M15 | Mensajes de acceso en la app (cuenta desactivada, sin empresa) | Juan | 2 | |
| M16 | Revalidar el acceso al abrir la app y al sincronizar | Juan | 2 | |
| Q1 | Tests de autorización (casos mínimos del documento de roles) | Juan | 3 | |

### Pendientes de semanas anteriores

| Código | Tarea | Responsable |
|---|---|---|
| I1 | Sacar el `JWT_SECRET` por defecto del compose | Nicolás Hernández |
| B8 | Tests del filtro de autenticación | Nicolás Hernández |
| — | Tests de `TripBean` | Nicolás Hernández |
| B7 | Eventos de un viaje para la web | Dámaso |
| B9 | ADR de mensajería | Dámaso |
| — | Renombrar al inglés la API del chofer | Dámaso |
| D3 | Modelo de fiscalización y auditoría | Mateo |
| — | Sacar los usuarios demo de la migración y decidir sobre las columnas de `trip` sin uso | Mateo |
| — | Detalle del viaje con sus eventos | Lucas |
| M8a | Foto del incidente: actualizar y cerrar el PR #26 | Nicolás Correa |
| G4 | gub.uy en la app: actualizar el PR #25 (en pausa) | Nicolás Correa |

## Dependencias

```mermaid
flowchart LR
  classDef first stroke-width:3px

  U0["U0 Contrato usuarios.md<br/>(Nicolás H) ★ día 1"]:::first
  U4c["Contrato empresas.md<br/>(Dámaso) ★ día 1"]:::first
  D4["D4 Migración y entidades<br/>(Mateo) ★ día 1-2"]:::first

  U1["U1 Primer admin<br/>(Nicolás H)"]
  U2["U2 API admin<br/>(Nicolás H)"]
  U3["U3 Revocación<br/>(Nicolás H)"]
  U4["U4 Solicitudes de empresa<br/>(Dámaso)"]
  U5["U5 Choferes de la empresa<br/>(Dámaso)"]
  U6["U6 Auditoría<br/>(Dámaso)"]
  W8["W8 Backoffice admin<br/>(Mateo)"]
  W9["W9 Pantalla funcionario<br/>(Lucas)"]
  W10["W10 Registrar mi empresa<br/>(Lucas)"]
  W11["W11 Choferes del responsable<br/>(Nicolás C)"]
  W12["W12 Login y menú por rol<br/>(Nicolás C)"]
  W13["W13 Consulta de auditoría<br/>(Lucas)"]
  M15["M15 y M16 Acceso en la app<br/>(Juan)"]
  Q1["Q1 Tests de autorización<br/>(Juan)"]

  U0 --> U1 & U2 & U3 & W8 & W12
  U4c --> U4 & U5 & W9 & W10 & W11
  D4 --> U4 & U6
  U1 --> U2 --> W8
  W12 --> W8 & W9 & W10 & W13
  U4 --> W9 & W10
  U5 --> W11
  U6 --> W13
  U3 --> M15
  U2 & U4 & U5 --> Q1
```

`──►` bloquea · ★ hacer primero. La web y la app trabajan contra los contratos sin esperar la implementación (modo demo o respuestas de prueba).

### Reglas para no pisarse

- **Contratos el día 1:** `docs/api/usuarios.md` (Nicolás H: login del backoffice, administrador, revocación) y `docs/api/empresas.md` (Dámaso: solicitudes y choferes). Avisar en el grupo cuando estén.
- **Migración (Mateo):** aditiva, en un archivo nuevo de `supabase/migrations/`. Sin datos de prueba ni contraseñas dentro de la migración: eso va en `scripts/dev/`.
- **Probar `main` en Docker después de cada merge:** dos errores de la semana 2 aparecieron recién al juntar ramas que andaban bien por separado.

### Plan de respaldo (camino crítico)

D4 y W8 (Mateo) están en el camino crítico: D4 frena a U4 y U6 (Dámaso), y de ellos dependen W9, W10, W13 y Q1. W8 es el paso 1 de la demo. Por eso:

1. **D4 mergeado el miércoles 28/10.** Mientras tanto, Dámaso arranca U4 con las tablas que ya existen. Si D4 no entró ese día, Dámaso agrega él mismo el motivo de rechazo y la tabla de auditoría en su PR, y Mateo actualiza su rama después.
2. **W8 en PR el lunes 2/11.** Si no está, lo toma Lucas, y Mateo pasa a D5 y a lo pendiente (D3).
3. **D5 no bloquea la demo:** si no está, la guía (Q3) arma los usuarios con el signup y la API.

## Demo de cierre (miércoles 4/11)

1. Backoffice: el **administrador** entra con el login interno y da de alta un **funcionario**.
2. Web: un usuario nuevo crea su cuenta y envía la **solicitud de su empresa**.
3. Web: el **funcionario** ve la solicitud y la **aprueba** → el usuario entra como **responsable**.
4. Web: el responsable **vincula a un chofer** (por cédula), da de alta un vehículo y le asigna un viaje.
5. App: el chofer entra y **ve el viaje**.
6. Backoffice: el administrador **desactiva** al chofer → en la app se le corta el acceso con un mensaje claro.
7. Backoffice: se muestra la **auditoría** (W13): quién habilitó, aprobó y desactivó a quién.

## En pausa

- **gub.uy** (G0 a G2 en el backend, G3 en la web, G4 en la app / PR #25): por recomendación del profesor.
- **Tracking y balanzas** (B10, B11), **subida de la foto** (M12), PDI, performance y frontoffice público: después de esta semana.

## Pendientes a no olvidar

- **Política de conflictos documentada** para la entrega final (implementada en M10).
- **GitLab de FING:** el código y el pipeline deben estar ahí para la entrega final.
- **Credenciales de Elastic Cloud de Antel.**
- Decisiones abiertas: unidad de capacidad y volumen (kg o toneladas), formato de fecha entre APIs, regla de "chofer ocupado" (CU-04 dice "en la misma fecha").
