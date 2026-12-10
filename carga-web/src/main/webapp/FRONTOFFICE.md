# Frontoffice de empresa — Lucas, semana 2

> La continuación de la semana 3 (detalle de viaje, W9, W10 y W13), los cambios
> de acceso y el estado actual de integración están en
> [Web — Lucas, semana 3](../../../../docs/web-semana-03-lucas.md).
> Lo que sigue conserva el registro histórico de la semana 2.

Continuación de W2–W4 y tareas W6, W7, W1 y G3 del brief de semana 2, dentro de `carga-web`, con HTML, CSS y JavaScript sin dependencias adicionales. Se respeta el acceso Web → EJB → CargaDS; el navegador solo consume REST y no contiene credenciales de base de datos.

## Estado y dependencias

| Tarea | Implementado en el front | Pendiente para cerrar la integración |
| --- | --- | --- |
| W6 | PR #14 ya mergeado. Rama local actualizada a `main` `154e781`. Login JWT real y recuperación `/auth/me` verificados con el responsable del seed. | Publicar los cambios nuevos mediante PR, después de revisarlos. |
| W7 | ABM con el contrato B2, inicio de permiso opcional, fechas de Montevideo y estados reales en el listado. CRUD y cambio de estado verificados contra las APIs del PR #19. | PRs #18 y #19 siguen abiertos; estas APIs todavía no están en `main`. |
| W1 | Formulario de Mateo adaptado a B3, selectores reales, vista previa y creación autenticada. Verificado que el viaje creado aparece en `/api/chofer/viaje-asignado`. | Merge de B3 y prueba visual conjunta en navegador y app Android. |
| G3 | Botón a `/carga-uy/api/auth/gubuy/login?client=web`; el guard explica cómo solicitar el rol de responsable. | No se encontró `docs/auth-gubuy.md` ni implementación G1/G2 en las ramas o PRs publicados. Falta acordar el retorno del token y probar con ID Uruguay en 8080. |

El estado de implementación local no equivale al criterio de terminado del brief: faltan los merges y las verificaciones externas indicadas. No se modificaron entidades, contratos del backend, migraciones, Dockerfile ni compose compartido.

## Probar sin las APIs pendientes

Abrir `index.html` desde un servidor HTTP y seleccionar **Probar con datos de ejemplo**. En WildFly, la entrada es `/carga-uy/`.

El modo de prueba es explícito y muestra un aviso permanente. Vehículos, viajes y sesión se guardan en `sessionStorage`, separados por contexto de aplicación. Sobreviven a recargas y navegación en la misma pestaña; al cerrarla se descartan. Salir borra la sesión, conservando los datos de ejemplo de esa pestaña para otro ingreso de prueba.

Los datos de prueba nunca se envían al backend. Si una API real falla o no existe, se muestra el error y se permite reintentar; no se cambia automáticamente a datos de ejemplo. El modo real se elige ingresando credenciales en el login.

Un servidor estático, como el de la vista local en el puerto 5173, solamente permite usar datos de ejemplo: no ejecuta los endpoints Java ni tiene un proxy al backend. Para ingresar con credenciales reales, el frontend debe servirse desde la aplicación en WildFly o mediante un proxy configurado al backend.

## Contratos de integración

La rama incorpora `main` hasta `154e781` (PR #15). El brief menciona `docs/api/empresa.md`, pero los contratos publicados son `docs/api/vehicle.md` del PR #18 (`dfe2d1a`) y `docs/api/trips.md`, `TripCreateDto` y `TripDto` del PR #19 (`c3615bc`, que incluye B2). Se consumen esos campos sin copiar las implementaciones del backend a la rama de Lucas. Las rutas se resuelven desde el contexto de la aplicación.

### Autenticación

`POST /api/auth/login`, conservando el cuerpo actual:

```json
{ "email": "responsable@empresa.uy", "password": "contraseña" }
```

El `AuthResource` integrado desde `main` devuelve un JWT y una **lista** de roles en el usuario. La vigencia predeterminada es de 12 horas:

```json
{
  "authenticated": true,
  "token": "jwt-del-servidor",
  "tokenType": "Bearer",
  "expiresIn": 43200,
  "user": { "id": 1, "email": "responsable@empresa.uy", "roles": ["RESPONSIBLE"] }
}
```

`assets/js/api.js` expone `CargaApi.apiFetch(path, options)`. Por defecto exige una sesión de responsable y agrega `Authorization: Bearer <token>`. Las peticiones de login y registro usan `authenticated: false`; un 401 de login muestra el error sin redirigir. Un 401 de una petición autenticada elimina la sesión y vuelve al login. El guard comprueba `user.roles.includes("RESPONSIBLE")`; conserva compatibilidad con el campo singular del contrato provisional anterior si no hay una lista de roles. El navegador no asigna roles ni fabrica tokens para el acceso real.

Al volver al login con una sesión real guardada, se consulta `GET /api/auth/me` con el Bearer antes de abrir Vehículos. La respuesta es directamente el usuario, sin un envoltorio `user`. Si el token está vencido o el usuario devuelto no tiene el rol requerido, se elimina la sesión. Si la validación falla, se mantiene disponible el formulario de ingreso. Una sesión de ejemplo se recupera sin consultar al servidor.

El registro conserva `POST /api/auth/signup` con `nationalId`, `email` y `password`. Luego vuelve al formulario de ingreso: crear una cuenta no le asigna el rol de responsable desde el navegador.

Salir del panel elimina el token local. Se retiraron las llamadas al antiguo `/api/auth/session`, que ya no existe en `main`. No se presupone un endpoint de revocación de tokens. El backend debe validar token, rol y pertenencia a la empresa en cada petición; el guard del navegador solamente controla la navegación.

### Vehículos

| Método | Ruta | Respuesta |
| --- | --- | --- |
| GET | `/api/empresa/vehiculos` | Array JSON; `[]` si no hay vehículos |
| POST | `/api/empresa/vehiculos` | 201, vehículo creado |
| PUT | `/api/empresa/vehiculos/{id}` | 200, vehículo actualizado |
| DELETE | `/api/empresa/vehiculos/{id}` | 204, sin contenido |

Ejemplo de elemento del listado; el cuerpo de alta/edición usa los mismos campos sin `id`:

```json
{
  "id": 1,
  "plate": "SAB 1234",
  "brand": "Volvo",
  "model": "FH",
  "weight": 8200,
  "capacity": 30,
  "permit": "P-001",
  "itvExpiresOn": "2027-06-30",
  "permitStartOn": "2026-10-22",
  "permitExpiresOn": "2027-09-30"
}
```

Peso y capacidad son positivos, con hasta dos decimales. El peso usa kg; la capacidad se compara con el volumen de las guías, sin convertir unidades desde el front. Los textos se recortan y la matrícula se convierte a mayúsculas. Las fechas usan `YYYY-MM-DD` y el día de `America/Montevideo`. `permitStartOn` es opcional: si se omite, B2 usa hoy al crear y conserva el valor al editar. El vencimiento no puede ser anterior al inicio. Al crear se exige documentación vigente; al editar se pueden conservar fechas vencidas. Se vuelve a consultar el listado después de cada modificación.

El servidor determina la empresa a partir del usuario autenticado y valida datos y pertenencia. No se envía `companyId`. El modo de prueba simula matrícula duplicada y rechaza la baja de vehículos con cualquier viaje registrado, como B2.

### Viajes

`GET /api/empresa/viajes` devuelve un array (o `[]`):

```json
[
  {
    "id": 1,
    "guide": { "id": 101, "origin": "Montevideo", "destination": "Salto" },
    "vehicle": { "id": 1, "plate": "SAB 1234" },
    "driver": { "id": 11, "name": "Ana Pérez" },
    "status": "ASSIGNED"
  }
]
```

Los estados `ASSIGNED`, `IN_PROGRESS` y `FINISHED` se muestran como Asignado, En curso y Finalizado. El botón **Actualizar** y la recarga consultan nuevamente la API sin caché. El front no simula eventos de chofer ni cambia estados reales: debe recibir el estado persistido por B3/B5/D2.

### Nueva guía y asignación (W1)

Se tomó el formulario con vista previa de `frontoffice/ciudadanos/nueva-guia.html`, rama de Mateo `feature/new.guide+entities-sparano`, commit `1834952`. Se adaptaron estilos, guard y transporte al frontoffice actual; no se incorporó su Resource provisional ni sus entidades.

Los selectores usan `GET /api/empresa/vehiculos` y `GET /api/empresa/choferes` (`[{"id": 2, "name": "chofer@demo.carga.uy"}]`). No contienen IDs fijos. Sin vehículos o choferes, o si una API falla, la creación queda deshabilitada y se permite actualizar las opciones.

`POST /api/empresa/viajes` recibe:

```json
{
  "origin": "Puerto de Montevideo",
  "destination": "Planta Durazno",
  "clientIndustry": "Forestal",
  "cargoVolume": 20,
  "guideAt": "2026-12-01T08:00",
  "vehicleId": 3,
  "driverId": 2
}
```

`guideAt` expresa hora de Montevideo, sin convertirla a UTC. Se validan obligatorios, límites de texto, números positivos, fecha de hoy o posterior, volumen ≤ capacidad y vigencia de permiso e ITV a la fecha de la guía. El servidor sigue siendo responsable de estas reglas, la autorización y la disponibilidad. Los errores conservan los datos del formulario. Después del éxito se bloquea otro envío y se ofrece volver al listado.

Observación para revisar en B3: en `TripBean.create` de la instantánea `c3615bc` no se encontró la comparación de `cargoVolume` contra la capacidad del vehículo. La validación del navegador no reemplaza ese control del servidor. Esta rama no modifica el EJB de otro integrante.

El modo demo incluye un vehículo y un chofer libres para probar la creación; persiste el viaje en la misma pestaña y nunca envía HTTP. Una sesión demo antigua puede conservar su flota anterior: se puede agregar un vehículo libre o abrir una pestaña nueva.

### gub.uy (G3, parcial)

El botón limpia la sesión anterior y abre el endpoint de inicio definido en el brief con `client=web`. La validación existente impide abrir el panel con un usuario sin rol de responsable y muestra un mensaje claro. No se inventó un mecanismo de retorno del token: falta el contrato G0 de Nicolás H, mencionado como pendiente en el PR #16. Tampoco se incorporó la rama descartada de Supabase Auth (issue #6).

La prueba de ID Uruguay requiere `APP_HTTP_PORT=8080`, G1/G2 y las credenciales privadas del backend. Los puertos alternativos de `DEPLOY.md` sirven para la empresa y el login interno, pero no permiten acreditar G3.

### Errores

Se espera un código HTTP de error y, opcionalmente, `{ "message": "Descripción para el usuario" }`. Se manejan errores de conexión, respuestas no JSON, listados con formato incorrecto, 401, 403, 404 y conflictos 409. Los valores recibidos se insertan como texto en las tablas y mensajes.

## Comprobación manual

1. Sin sesión, abrir Vehículos, Viajes o Nuevo viaje: debe volver al login. Un usuario sin token o con rol distinto de `RESPONSIBLE` no debe ingresar al panel. Con una sesión real guardada, volver al login debe validar `/api/auth/me` antes de abrir Vehículos. Un 401 debe borrar la sesión y pedir ingresar nuevamente.
2. Ingresar en modo de prueba y recargar: debe conservar la sesión y mostrar el aviso de datos de ejemplo.
3. Agregar un vehículo, editarlo, recargar y darlo de baja. Cancelar una baja debe conservar el vehículo. Probar campos vacíos, texto con espacios, peso/capacidad cero o negativos y fechas inválidas o vencidas al dar de alta.
4. Intentar repetir una matrícula y dar de baja un vehículo de ejemplo con viaje activo: debe mostrar el conflicto sin perder el formulario ni modificar el listado.
5. Abrir Viajes y Nuevo viaje. Completar la guía, elegir un vehículo y un chofer libres y crear. Revisar la vista previa y verificar que el viaje aparece en el listado. Salir y volver atrás no debe habilitar el panel sin sesión.
6. Con B2/B3 desplegados: repetir el ABM, comprobar el viaje en la API/app del chofer, registrar inicio y actualizar Viajes para ver `IN_PROGRESS`. Forzar un 401 y comprobar que se elimina la sesión.

Compilar con `.\mvnw.cmd clean verify` desde la raíz. Maven verifica los módulos Java y el empaquetado, no el navegador.

## Verificación de la integración con main

Además de `.\mvnw.cmd clean verify`, ejecutar desde la raíz:

```text
node --test tests/web/auth.test.cjs tests/web/nueva-guia.test.cjs
```

Las pruebas Java comprueban JWT e idempotencia del chofer. Las 23 pruebas JavaScript sin servidor ejecutan HTML/scripts reales con un DOM mínimo: autenticación, Bearer, rol, demo, selectores, DTO B3, validaciones, conflictos y prevención de envíos repetidos. Una prueba adicional, deshabilitada por defecto, usa las APIs reales locales.

Para esa prueba adicional, cargar primero los usuarios y el seed según `DEPLOY.md`, y desplegar B2/B3. **Solo contra la base Docker local:** finaliza el viaje demo previo, crea datos y deja un nuevo viaje en curso.

```powershell
$env:CARGA_LIVE_URL = 'http://127.0.0.1:8280'
node --test tests/web/auth.test.cjs tests/web/nueva-guia.test.cjs
Remove-Item Env:\CARGA_LIVE_URL
```

El 22/10 se verificaron las 24 pruebas contra WildFly con B2/B3 del PR #19: CRUD persistido, creación desde el script real del formulario, consulta del nuevo viaje desde el endpoint del chofer y cambio a `IN_PROGRESS` después de `TRIP_START`. No se verificó la interfaz de Android ni el renderizado en navegador: no había navegador habilitado en la sesión.

## Entorno local de integración del 22/10

Los cuatro contenedores quedaron activos, con aplicación en 8280, administración en 10190, PostgreSQL en 5433, mocks en 8281 y RabbitMQ en 5673/15673. Solo se cambió el `.env` ignorado por Git; 8080 estaba ocupado por Apache y 8081 por otro proyecto.

Para verificar sin mezclar los PRs ajenos en la rama de Lucas se creó un worktree separado en `%TEMP%/carga-uy-lucas-semana2-integration`, basado en `origin/feature/api-viajes` (`c3615bc`), y se copió allí el `webapp` de Lucas. Se compiló y desplegó ese EAR en el contenedor local. **El EAR activo contiene las APIs pendientes del PR #19; todavía no pertenecen a `main`.** Reconstruir el Dockerfile desde esta rama reemplaza ese EAR por el de esta rama y deja las APIs de empresa pendientes hasta que entren sus PRs.

Para actualizar esa copia de prueba con cambios del front y volver a desplegar:

```powershell
$integration = Join-Path $env:TEMP 'carga-uy-lucas-semana2-integration'
Copy-Item carga-web/src/main/webapp -Destination (Join-Path $integration 'carga-web/src/main') -Recurse -Force
.\mvnw.cmd -f (Join-Path $integration 'pom.xml') clean verify
docker cp (Join-Path $integration 'carga-ear/target/carga-ear.ear') carga-app:/tmp/carga-ear-lucas-s2.ear
docker exec carga-app /opt/jboss/wildfly/bin/jboss-cli.sh --connect '--command=deploy /tmp/carga-ear-lucas-s2.ear --name=carga-ear.ear --runtime-name=carga-ear.ear --force'
```
