# Brief S3 — Mateo — Web + Base de datos

## Contexto

Tus entidades entraron con el PR #27. Esta semana preparás la base para la **cadena de habilitación** (solicitudes de empresa y auditoría), los **datos de prueba** con todos los roles y la **pantalla del administrador** en el backoffice.

## ⚠️ Estás en el camino crítico

- **D4 tiene que estar mergeado el miércoles 28/10.** Dámaso (U4, U6) depende de él, y de Dámaso dependen Lucas y Juan. Si no entró ese día, Dámaso agrega la columna y la tabla de auditoría en su PR y vos actualizás tu rama después.
- **W8 tiene que estar en PR el lunes 2/11.** Es el paso 1 de la demo. Si no está, lo toma Lucas y vos pasás a D5 y a D3.
- Subí PRs chicos y temprano, aunque falten detalles: es más fácil ayudarte con algo subido.

## Pendiente de semanas anteriores (después de D4)

- **D3 — Modelo de fiscalización y auditoría:** migración y entidades de `inspection_case`, `inspection_resolution`, `defense_statement` e `inspection_case_action`, parámetros de fiscalización configurables y un trigger que impida `UPDATE` y `DELETE` en `inspection_case_action`. Ver el brief de la semana 2. Es la base de la fiscalización.
- **Datos de prueba fuera de la migración:** la migración del #27 crea usuarios demo con contraseña conocida dentro de `supabase/migrations/`, que también se aplica a Supabase. Moverlos a `scripts/dev/` (lo cubre D5).
- **Columnas sin uso:** la migración del #27 agrega `trip.status`, `updated_at` y `version`, pero la entidad las calcula (`@Transient`). Documentar la decisión o quitarlas, acordándolo con el equipo.

## Tareas

### D4 — Migración y entidades de habilitación (M · 2 pts) — ⚠️ mergeado el mié 28/10
- Migración nueva en `supabase/migrations/`, **aditiva** y sin datos de prueba:
  - `company_application`: agregar el **motivo de rechazo**.
  - **Tabla de auditoría** de habilitaciones (por ejemplo `access_audit`): quién (`actor_user_id`), acción, usuario afectado, empresa, rol, motivo y fecha. Con un **trigger que impida `UPDATE` y `DELETE`**.
- Entidades JPA `CompanyApplication` y la de auditoría (nombres en inglés, mismo estilo que el resto).
- **Terminado:** la migración corre en una base de Docker nueva; un `update` o `delete` sobre la auditoría falla; las entidades despliegan. Avisar en el grupo: Dámaso (U4, U6) y Nicolás H (U2) dependen de esto.

### D5 — Datos de prueba con todos los roles (M · 2 pts)
- Ampliar `scripts/dev/seed-chofer-demo.sql` (o un script nuevo en `scripts/dev/`): un administrador, un funcionario, dos empresas con su responsable, choferes vinculados y sin vincular, una solicitud **pendiente** y una **rechazada**, vehículos y viajes en distintos estados.
- Contraseñas: nada en texto plano; generar el hash con `POST /api/auth/signup` en Docker y copiarlo (contraseña de desarrollo en un comentario).
- **Terminado:** con la base de Docker recién creada, el script corre sin errores, se puede correr dos veces sin duplicar y alcanza para la demo de cierre.

### W8 — Backoffice del administrador (L · 3 pts) — ⚠️ PR el lun 2/11
- En `carga-web/src/main/webapp/backoffice/administradores/`: listado de usuarios con filtro por rol y estado, alta de funcionario o autoridad, asignar y quitar roles, activar y desactivar.
- Consume la API de Nicolás H (U2) según `docs/api/usuarios.md`; mientras tanto, respuestas de prueba. Usa la estructura y el login del backoffice de Nicolás C (W12).
- Mensajes claros para los errores del servidor (por ejemplo, "no podés quitarte tu propio rol de administrador").
- **Terminado:** desde la pantalla se da de alta un funcionario, que después entra y ve su menú.

## Ramas sugeridas
`feature/modelo-fiscalizacion` · `feature/migracion-habilitaciones` · `feature/datos-prueba-roles` · `feature/backoffice-admin`
