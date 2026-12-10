# Brief S4 — Lucas — Frontoffice público

## Contexto

La letra pide funcionalidades **públicas**, para cualquier visitante sin cuenta: la **validación de permisos de empresas** y los **listados de información pública**. Esta semana las armás vos, de punta a punta: una API pública chica y sus pantallas. No dependen de nadie y no chocan con otras tareas.

Tareas **prioritarias para el sábado**; como máximo, el domingo a la noche.

## Pendiente de semanas anteriores

- **Ramas viejas:** borrar `feature/web-gestion-viajes-empresas-auditoria` y `feature/web-frontoffice-lucas` si no queda nada sin mergear.

## Tareas

### CU-25 — Validación de permisos de empresas (domingo)
- Un visitante ingresa el RUT de una empresa y ve si está habilitada y si sus permisos están vigentes.
- Endpoint público (`@PermitAll`) que responde **solo lo que se consulta**: el estado de esa empresa (habilitada o no, con permisos vigentes o vencidos). No devuelve listas de vehículos, matrículas ni datos de choferes o usuarios (protección de datos personales, sección 4 de la letra).
- **Terminado:** una empresa habilitada y una con un permiso vencido se ven distinto; un RUT inexistente muestra un mensaje claro.

### CU-24 — Listados de información pública (domingo)
- Listados agregados para el visitante (por ejemplo, empresas habilitadas, cantidad de vehículos habilitados y viajes realizados por período).
- La letra exige que la información pública esté **agregada de forma que no permita identificar a una empresa, un vehículo o un chofer**, y que se **defina y justifique un umbral mínimo de agregación**. Por ejemplo: no mostrar un grupo (rubro o departamento) si tiene menos de 5 empresas. Documentar el umbral elegido y el motivo en `docs/api/publico.md`.
- **Terminado:** página pública accesible sin login, con datos de la base, que oculta los grupos por debajo del umbral.

### Para las dos
- Pantallas en `carga-web/src/main/webapp/` (frontoffice público), con acceso desde `index.html` sin iniciar sesión.
- Contrato en `docs/api/publico.md` (campos en inglés) y tests de los endpoints, incluido que no exponen datos de más.

## Ramas sugeridas
`feature/frontoffice-publico`
