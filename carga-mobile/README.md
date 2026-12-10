# carga-mobile — app del chofer

App Android (Kotlin + Jetpack Compose) para los casos de uso del chofer: consultar el viaje asignado y registrar eventos, **también sin conexión**.

## Arquitectura de datos (offline-first)

```text
ui/ (pantallas)  ──►  TripRepository  ──►  Room (trips, trip_events)      ← la UI lee siempre de acá
                            │
                            ├─ refreshAssignedTrip() ──► GET  /chofer/viaje-asignado
                            └─ registerEvent() ──► guarda PENDING + encola SyncWorker
                                                           │ (WorkManager, espera red)
                                                           ▼
                                                   POST /chofer/eventos
```

| Paquete | Qué hay |
|---|---|
| `data/local` | Room: entidades, DAOs y base `carga-uy.db` |
| `data/remote` | Retrofit: `ChoferApi`, DTOs del contrato, `FakeChoferApi`, interceptores (token y `X-Correlation-ID`) |
| `data/repository` | `RoomTripRepository` (offline-first) y `EventValidator` (reglas que se validan antes de guardar) |
| `sync` | `SyncWorker`, `EventSyncer` y el planificador con WorkManager |
| `di` | `AppContainer`: arma todas las dependencias |

### Sincronización

Cada evento lleva un **UUID generado en el dispositivo**. Si el mismo evento llega dos veces, el servidor responde `DUPLICATE` y no lo duplica.

| Respuesta del servidor | Qué hace la app |
|---|---|
| `CREATED` o `DUPLICATE` | Marca el evento como enviado |
| `REJECTED` | Lo marca rechazado con el motivo; no lo reintenta |
| 401 | Los eventos siguen pendientes y se pide volver a iniciar sesión |
| 403 | Los eventos siguen pendientes; no se reintenta |
| Sin red o 5xx | Reintenta más tarde (backoff exponencial de WorkManager) |

## Configuración personal (`local.properties`)

`local.properties` no se sube a Git. Agregar, según cómo levantes el backend:

```properties
# URL del backend vista desde el emulador (10.0.2.2 = la PC). Terminar con "/".
# Docker por defecto: http://10.0.2.2:8080/carga-uy/api/
carga.apiBaseUrl=http://10.0.2.2:8080/carga-uy/api/

# true = API simulada (no necesita backend). false = usa el backend real en Docker.
carga.useFakeApi=false

# Solo con la API simulada: OK | NO_TRIP | UNAUTHORIZED | FORBIDDEN | NETWORK_ERROR
carga.fakeApiBehavior=OK
```

Después de cambiar algo: **File > Sync Project with Gradle Files**.

## Login con Keycloak en el emulador (G4, CU-01)

El botón **"Ingresar con Keycloak"** abre en el navegador del sistema `/carga-uy/api/auth/gubuy/login?client=app` (Keycloak reemplazó a gub.uy; la ruta se mantiene).

Keycloak (`carga-keycloak`, puerto `8090`) y la URI de vuelta (`OIDC_REDIRECT_URI`) usan `localhost`, la misma que la web. Por eso, para este ingreso **la app tiene que usar `localhost` y no `10.0.2.2`**: el ingreso guarda una cookie de seguridad en el sitio donde empieza, y si empieza en `10.0.2.2` y vuelve a `localhost`, el navegador no la manda y el ingreso se rechaza.

En `local.properties` (con el puerto de tu `APP_HTTP_PORT`, `8080` por defecto):

```properties
carga.apiBaseUrl=http://localhost:8080/carga-uy/api/
```

Y con el emulador **ya encendido**, redirigí los dos puertos hacia la PC con `adb reverse`:

```bash
adb reverse tcp:8080 tcp:8080
```

```bash
adb reverse tcp:8090 tcp:8090
```

Las redirecciones se borran cada vez que se apaga el emulador: si lo reiniciás, volvé a correrlas (si no, la app no llega al backend). `adb wait-for-device` espera a que arranque. La versión debug permite HTTP hacia `10.0.2.2` y `localhost` (`app/src/debug/res/xml/network_security_config.xml`).

1. Asegurate de tener el backend en Docker corriendo con `docker compose up` (`carga-app` en el `8080` y `carga-keycloak` en el `8090`).
2. Con `carga.apiBaseUrl` en `localhost`, sincronizá Gradle y reinstalá la app.
3. Ejecutá los dos `adb reverse` con el emulador encendido.
4. En la pantalla de login de la app, tocá **"Ingresar con Keycloak"**.
5. Entrá con el usuario de prueba `chofer` (contraseña `Demo1234`, cédula `87654321`, rol `DRIVER` en el seed): el backend devuelve un código de un solo uso por el deep link `cargauy://login?code=...`, la app lo canjea por nuestro JWT y lo guarda cifrado con `EncryptedTokenStore`.
6. Si el usuario no tiene el rol `DRIVER`, la app muestra el mensaje *"Tu usuario no tiene el rol de Chofer (DRIVER)."* y no inicia sesión. El `client_secret` de Keycloak nunca se incluye en la app.

## Probar sin conexión e incidentes con foto en el emulador (M8a)

1. Correr la app, entrar y ver el viaje.
2. Activar el **modo avión** en el emulador.
3. Ir a **Registrar Evento del Viaje** > **Incidente en ruta**, completar la descripción y usar **Sacar foto** o **Elegir foto**: la imagen se comprime a JPEG en el almacenamiento interno (`filesDir/incident_photos/`) y queda asociada al evento como pendiente de subir.
4. Cerrar y abrir la app: el viaje, los eventos pendientes y la foto del incidente siguen ahí y se muestran en el detalle de "Mi Viaje".
5. Quitar el modo avión: los eventos se envían solos.

Para ver qué pasa por dentro, en Android Studio: **View > Tool Windows > App Inspection**

- **Database Inspector**: tablas `trips` y `trip_events` (columnas `syncState`, `photoLocalPath`, `photoPendingUpload`).
- **Background Task Inspector**: el trabajo `carga-event-sync`, sus reintentos y el resultado.

## Tests

```bash
./gradlew testDebugUnitTest
```

- `AuthRepositoryTest`: login interno, login por deep link de Usuario gub.uy (`cargauy://login`), validación de rol `DRIVER` e interceptor JWT.
- `SessionExpiryTest`: lectura de vencimiento (`exp`) del JWT y avisos de expiración.
- `EventValidatorTest`: reglas de los eventos (orden, volúmenes, capacidad, incidente).
- `EventSyncerTest`: sincronización con la API simulada (lotes, idempotencia, 401, 403, sin red, rechazados, conservación de fotos pendientes de subir).
- `TripConflictsTest`: avisos de cambios del viaje en el servidor.

## Pendiente

- **Subida de fotos de incidentes al servidor (M12)**: planificada para la semana 3; las fotos quedan guardadas localmente y marcadas con `photoPendingUpload = true`.
