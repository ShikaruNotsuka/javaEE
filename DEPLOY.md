# Correr carga.uy en la PC (backend en Docker + app del chofer en el emulador)

Guía para levantar el entorno completo en Windows y probar la app móvil contra el backend real.

```text
Emulador Android ──HTTP──► 10.0.2.2:8280 ─► carga-app (WildFly 41 EE 10 + EAR)
  (app del chofer)            (= la PC)            │
                                                   ├─► carga-db      PostgreSQL local (puerto 5433)
                                                   ├─► carga-broker  RabbitMQ
                                                   └─► carga-mocks   balanzas y PDI simuladas
```

## Requisitos

- Docker Desktop
- Android Studio con un emulador creado (Device Manager)
- El repo actualizado (`git pull` en `main`)

## 1. Puertos en `.env`

En la raíz del repo, `.env` (no se sube a Git). Si otro proyecto ya usa el 8080 o el 5432 (por ejemplo, otro stack de Docker o un PostgreSQL instalado), agregar:

```dotenv
APP_HTTP_PORT=8280
APP_MGMT_PORT=10190
DB_HOST_PORT=5433
MOCKS_HOST_PORT=8281
BROKER_AMQP_HOST_PORT=5673
BROKER_UI_HOST_PORT=15673
```

Si no hay conflicto, se pueden omitir y se usan 8080, 9990, 5432, 8081, 5672 y 15672. **Todo lo que sigue asume 8280**; si usás otro puerto, reemplazalo.

## 2. Levantar el backend

Con Docker Desktop abierto, desde la raíz del repo:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/docker-start.ps1
```

La primera vez tarda varios minutos (compila el EAR dentro de Docker). Para comprobar:

- http://127.0.0.1:8280/carga-uy/api/health → `{"status":"UP","database":"UP"}`

Usar `127.0.0.1` y no `localhost` si hay otro servicio escuchando en el mismo puerto en IPv6.

Después de cada `git pull` con cambios en el backend, reconstruir: `docker compose up -d --build carga-app`.

## 3. Crear el chofer de prueba

La base local de Docker arranca vacía (solo esquema y roles). Hacen falta un responsable y un chofer con viaje asignado.

**3.1. Registrar los usuarios por la API** (así la contraseña queda con hash PBKDF2):

```powershell
$api = "http://127.0.0.1:8280/carga-uy/api"
Invoke-RestMethod -Method Post -Uri "$api/auth/signup" -ContentType 'application/json' -Body '{"nationalId":"11111111","email":"responsable@demo.carga.uy","password":"Demo1234"}'
Invoke-RestMethod -Method Post -Uri "$api/auth/signup" -ContentType 'application/json' -Body '{"nationalId":"22222222","email":"chofer@demo.carga.uy","password":"Demo1234"}'
```

**3.2. Roles, empresa, vehículo, guía y viaje** con el script `scripts/dev/seed-chofer-demo.sql` (se puede correr más de una vez, no duplica):

```powershell
Get-Content scripts/dev/seed-chofer-demo.sql | docker exec -i carga-db psql -U postgres -v ON_ERROR_STOP=1
```

Al final muestra el viaje creado (`trip_id`, origen, destino, vehículo `ATP 1234`, chofer).

| Usuario | Contraseña | Rol |
|---|---|---|
| `chofer@demo.carga.uy` | `Demo1234` | `DRIVER` |
| `responsable@demo.carga.uy` | `Demo1234` | `RESPONSIBLE` |

> Solo para la base local de Docker. No ejecutar el script contra una base compartida o de producción.

**3.2b. Nodos de balanza para el mock (CU-07)** con `scripts/dev/seed-nodes.sql`. Sin estos nodos, los pesajes que devuelve el mock no se pueden guardar (`weighing` tiene una FK a `peripheral_node`):

```powershell
Get-Content scripts/dev/seed-nodes.sql | docker exec -i carga-db psql -U postgres -v ON_ERROR_STOP=1
```

**3.3. (Opcional) Probar la API sin la app:**

```powershell
$token = (Invoke-RestMethod -Method Post -Uri "$api/auth/login" -ContentType 'application/json' -Body '{"email":"chofer@demo.carga.uy","password":"Demo1234"}').token
Invoke-RestMethod -Uri "$api/chofer/viaje-asignado" -Headers @{ Authorization = "Bearer $token" }
```

## 4. Configurar la app

Crear `carga-mobile/local.properties` (no se sube a Git):

```properties
sdk.dir=C\:\\Users\\<tu-usuario>\\AppData\\Local\\Android\\Sdk
carga.apiBaseUrl=http://10.0.2.2:8280/carga-uy/api/
carga.useFakeApi=false
```

- `10.0.2.2` es la PC vista desde el emulador.
- `carga.useFakeApi=true` usa la API simulada (no necesita backend).
- Android Studio completa `sdk.dir` solo si falta.

## 5. Correr la app

1. Android Studio → **File > Open** → carpeta `carga-mobile` (no la raíz del repo).
2. Esperar a que sincronice Gradle. Funciona con el JDK que trae Android Studio (Gradle 9.1 soporta de Java 17 a 25), sin configurar nada. Si pide el SDK 35, aceptar la instalación.
3. Arrancar el emulador y apretar **Run ▶**.
4. Entrar con `chofer@demo.carga.uy` / `Demo1234`. Debe aparecer el viaje Puerto de Montevideo → Planta Durazno.

## 6. Probar la sincronización sin conexión

1. Activar el **modo avión** en el emulador.
2. Registrar "Iniciar viaje": queda como pendiente.
3. Cerrar y abrir la app: el viaje y el pendiente siguen ahí.
4. Quitar el modo avión: el evento se envía solo.
5. Verificar que llegó una sola vez:

```powershell
docker exec carga-db psql -U postgres -c "select id, event_type, event_at from trip_event"
```

Para ver qué pasa dentro de la app: Android Studio → **App Inspection** → *Database Inspector* (tablas `trips` y `trip_events`) y *Background Task Inspector* (trabajo `carga-event-sync`).

## Volver a empezar

- **Viaje de nuevo en estado asignado** (borra los eventos de la base local):
  `docker exec carga-db psql -U postgres -c "delete from trip_event"`
  y en el emulador: **Settings > Apps > carga.uy > Storage > Clear storage**.
- **Base local desde cero** (por ejemplo, después de una migración nueva):
  `powershell -ExecutionPolicy Bypass -File scripts/docker-stop.ps1 -Volumes`, luego los pasos 2 y 3.

## Problemas conocidos

| Síntoma | Causa | Solución |
|---|---|---|
| El compose no levanta o `localhost:8080` muestra otra cosa | Otro servicio usa el puerto | Paso 1 |
| `GET /chofer/viaje-asignado` responde 500: *"does not permit specifying an alias for fetch joins"* | Bug en `ChoferBean` | Rama `fix/semana1-correcciones` (hasta que esté en `main`) |
| Gradle: *"IllegalArgumentException: 25.0.3"* al sincronizar | Gradle 8.x no corre con el JDK 25 de Android Studio | Actualizar `main` (usa Gradle 9.1) |
| La app queda en la pantalla de inicio y el emulador no responde | Emulador congelado después de estar suspendido | Device Manager → ⋮ → **Cold Boot Now** |
| La app muestra "sin viaje" | El chofer no tiene viaje asignado, o la app usa la API simulada | Paso 3.2 y revisar `carga.useFakeApi=false` |
| `docker compose up` falla con *"required variable JWT_SECRET is missing a value"* | Falta `JWT_SECRET` en `.env` | Generarla (ver `.env.example`) o borrar `.env` y correr `docker-start`, que la crea |
| Login responde 500 (WildFly local, sin Docker) | Falta `JWT_SECRET` | Definirla como variable de entorno antes de arrancar WildFly |