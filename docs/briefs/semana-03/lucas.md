# Brief S3 — Lucas — Web

## Contexto

Tu frontoffice de empresa ya funciona de punta a punta. Esta semana sumás las pantallas de la **cadena de habilitación**: el **funcionario** que aprueba empresas, el **usuario nuevo** que pide dar de alta la suya, y la **consulta de la auditoría** para el administrador.

## Pendiente de semanas anteriores (terminar primero)

- **Detalle del viaje con eventos:** pantalla con los eventos que registró el chofer (inicio, cargas, incidentes, fin). Usa `GET /api/empresa/viajes/{id}/eventos` (B7 de Dámaso); mientras tanto, modo demo.
- **G3 (vuelta del login con gub.uy):** en pausa por recomendación del profesor. No hace falta tocarlo esta semana.

## Tareas

### W9 — Pantalla del funcionario (L · 3 pts)
- En `carga-web/src/main/webapp/frontoffice/funcionarios/`: listado de solicitudes de empresa con filtro por estado, detalle, **aprobar** o **rechazar con motivo**, y listado de empresas habilitadas.
- Consume la API de Dámaso (U4) según `docs/api/empresas.md` (día 1); mientras tanto, modo demo. Usa la estructura y el menú por rol de Nicolás C (W12).
- **Terminado:** el funcionario aprueba una solicitud y ese usuario, al volver a entrar, ve el panel de responsable.

### W10 — "Registrar mi empresa" (M · 2 pts)
- Un usuario que entra **sin roles** ve un formulario para pedir el alta de su empresa (razón social, nombre comercial, RUT, dirección) y después el **estado de su solicitud** (pendiente, rechazada con motivo, aprobada).
- Hoy la web solo deja entrar a responsables: ajustar el acceso con Nicolás C (W12).
- **Terminado:** con una cuenta nueva se envía la solicitud, se ve "pendiente" y, cuando el funcionario la aprueba, se entra al panel.

### W13 — Consulta de la auditoría (M · 2 pts)
- Pantalla en el backoffice del administrador: historial de habilitaciones (quién aprobó, rechazó, vinculó, desvinculó, dio o quitó un rol, activó o desactivó), con filtro por usuario, por empresa y por fecha. Solo lectura.
- Consume el endpoint de consulta de U6 (Dámaso). Coordinar con Mateo, que arma el resto del backoffice (W8).
- **Terminado:** después de la demo de cierre se ve la historia completa en la pantalla.

## Respaldo: backoffice del administrador (W8 de Mateo)
- W8 es el paso 1 de la demo (el administrador da de alta un funcionario). Tiene que estar en PR el **lunes 2/11**.
- Si no está, lo tomás vos: listado de usuarios, alta de funcionario o autoridad, roles y activar o desactivar, contra la API de Nicolás H (U2). Mateo pasa a D5 y a lo pendiente.
- Para que no cueste retomarlo, W13 (auditoría) va en el mismo backoffice: coordiná con Mateo la estructura desde el principio.

## Ramas sugeridas
`feature/web-detalle-viaje` · `feature/web-funcionario` · `feature/web-solicitud-empresa` · `feature/web-auditoria`
