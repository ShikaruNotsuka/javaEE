# Brief S1 — Nicolás Correa — Móvil

## Contexto

Arrancás la app Android del chofer. Esta semana te encargás de **la estructura de la app y las pantallas**; Juan se encarga de **los datos locales y la sincronización**. Para que no se pisen: vos sos dueño de `ui/` y `navigation/`, Juan de `data/` y `sync/`.

Stack acordado: **Kotlin + Jetpack Compose + Room + WorkManager + Retrofit/OkHttp**.

## Tareas

### M1 — Esqueleto de la app (M · 2 pts) — ⚠️ prioridad día 1 (destraba a Juan)
- **Qué:** proyecto Android Studio en `carga-mobile/` (fuera del reactor Maven; usa Gradle):
  - paquetes `ui/`, `navigation/`, `data/`, `sync/`; Navigation Compose; Retrofit + OkHttp.
  - URL base configurable por build type: en debug `http://10.0.2.2:8180/carga-uy/api/` (así ve el emulador al WildFly local).
  - `network_security_config` que permite HTTP **solo en debug y solo para 10.0.2.2** (en producción, HTTPS).
  - `.gitignore` de Android (no subir `build/`, `local.properties`).
- **Terminado:** clonar el repo, abrir `carga-mobile/` y correr en el emulador sin configuración extra. Mergeado el día 1.

### M2 — Login del chofer (M · 2 pts)
- **Qué:** pantalla de login contra `POST /api/auth/login` (B1). Guardar el token cifrado (`EncryptedSharedPreferences` o DataStore + Keystore). Interceptor de OkHttp que agrega `Authorization: Bearer`. Si responde 401 → volver al login.
- **Depende de:** B1 (formato del token, día 1).
- **Terminado:** login con el chofer demo; cerrar y abrir la app mantiene la sesión.

### M3 — Pantallas "Mi viaje" y "Registrar evento" (M · 2 pts)
- **Qué:**
  - **Mi viaje:** guía (origen, destino, rubro, volumen, fecha), vehículo y estado. Indicador "sin conexión / pendientes de enviar".
  - **Registrar evento:** botones según el estado (Iniciar viaje, Carga parcial, Descarga parcial, Incidente, Finalizar) con formulario según el tipo (volumen, descripción). La foto queda como botón deshabilitado ("próximamente").
  - Las pantallas leen y escriben **a través del repositorio de Juan** (M5), no llaman a la API directamente.
- **Terminado:** se ve el viaje y se registra un evento, con o sin conexión.

## Ramas sugeridas
`feature/mobile-esqueleto` · `feature/mobile-login` · `feature/mobile-pantallas-viaje`

## Fuera de alcance
Login con gub.uy (AppAuth, semana 2), fotos (semana 2).
