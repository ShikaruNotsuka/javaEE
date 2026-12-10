# Brief S3 — Dámaso — Backend (empresas y choferes)

## Contexto

Esta semana sos el dueño de cómo **entra una empresa al sistema**: un usuario envía la solicitud, un funcionario la aprueba o la rechaza, y al aprobarla el usuario queda como responsable. Después el responsable vincula a sus choferes. Todo eso tiene que quedar **auditado**. Las tablas ya existen (`company_application`, `company`, `company_membership`); Mateo agrega lo que falta (D4).

## Pendiente de semanas anteriores (terminar primero)

- **B7 — Eventos de un viaje para la web:** `GET /api/empresa/viajes/{id}/eventos`, solo si el viaje es de la empresa del responsable. Lo espera Lucas para el detalle del viaje.
- **B9 — ADR de mensajería:** `docs/adr/` con la decisión entre JMS (tu spike) y RabbitMQ, la política de entrega y las alternativas descartadas. Es la base del tracking. Nicolás C espera esta decisión para el simulador de tracking (mocks de nodos periféricos): acordá con él también el contrato `docs/api/nodos-perifericos.md`.
- **Nombres en inglés en la API del chofer:** renombrar `ChoferBean`, `ChoferResource`, `ViajeAsignadoDto`, `RegistroEventoDto`, `RespuestaEventoDto` y los campos y variables en español (`viajeId`, `estadoActualViaje`, `procesadoEn`, `mensaje`, `latitud`, `longitud`, `obtenerViajeAsignado`, etc.). Las **rutas no cambian**. La app no usa los campos de respuesta en español, pero hay que actualizar `docs/api/chofer.md`. PR chico y aparte.

## Tareas

### Respaldo si se atrasa la migración (D4 de Mateo)
- No esperes a D4 para arrancar: aprobar y rechazar solicitudes usa tablas que ya existen (`company_application`, `company`, `company_membership`, `app_user_role`).
- D4 tiene que estar mergeado el **miércoles 28/10**. Si no entró ese día, agregá vos el motivo de rechazo y la tabla de auditoría (con el trigger que impide `UPDATE` y `DELETE`) en una migración nueva dentro de tu PR, y avisá a Mateo para que actualice su rama.

### U4 — Solicitudes de empresa (L · 3 pts) — ⚠️ contrato el día 1
- **Día 1:** `docs/api/empresas.md` con los endpoints de U4 y U5, JSON de ejemplo (campos en inglés) y errores. Lo usan Lucas (W9, W10, W13), Nicolás C (W11) y Juan (Q1).
- **Usuario sin empresa:** envía la solicitud (razón social, nombre comercial, RUT, dirección) y consulta su estado. Una sola solicitud pendiente por usuario; no puede pedir si ya pertenece a una empresa.
- **Funcionario** (`@RolesAllowed(Roles.OFFICIAL)`): lista las solicitudes (filtro por estado), las aprueba o las rechaza con motivo.
- **Al aprobar, en una transacción:** crear la `company`, el `company_membership` y asignar el rol `RESPONSIBLE`; guardar `reviewed_by_user_id` y `resolved_at`. Un solo responsable por empresa; RUT único.
- **Terminado:** probado en Docker; un responsable o un chofer reciben 403 en los endpoints del funcionario; tests del EJB.

### U5 — Choferes de la empresa (M · 2 pts)
- Ya existe `GET /api/empresa/choferes`. Agregar: **vincular** un chofer por cédula de un usuario registrado (rol `DRIVER` + `company_membership`) y **desvincular**.
- Reglas: el usuario no puede pertenecer a otra empresa; no se desvincula a un chofer con un viaje sin terminar; al desvincular se le quita el rol `DRIVER` si no tiene otra empresa.
- **Terminado:** el chofer vinculado aparece en el selector de la nueva guía; uno desvinculado deja de ver viajes en la app.

### U6 — Auditoría en los servicios (M · 2 pts)
- Cada aprobación, rechazo, vinculación y desvinculación se registra en la tabla de auditoría de Mateo (D4): quién, qué acción, a quién, sobre qué empresa, motivo y cuándo.
- Acordar con Nicolás H un mismo helper o servicio para que U2 registre igual.
- Endpoint de consulta para el administrador (o el funcionario): filtrar por usuario o por empresa.
- **Terminado:** después de la demo se ve la historia completa; un `update` o `delete` sobre la tabla falla (trigger de D4).

## Ramas sugeridas
`feature/api-eventos-viaje` · `docs/adr-mensajeria` · `refactor/api-chofer-ingles` · `feature/solicitudes-empresa` · `feature/choferes-empresa` · `feature/auditoria`
