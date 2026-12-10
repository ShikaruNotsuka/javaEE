# Tecnologías del Componente Móvil (`carga-mobile`)

Este documento describe el stack tecnológico acordado para la aplicación Android del chofer (**Frontoffice Móvil** de `carga.uy`), el rol que cumple cada librería dentro de la arquitectura **Offline-First**, y cómo se divide el trabajo entre los paquetes del módulo `carga-mobile/`.

---

## 1. Resumen del Stack Acordado

| Tecnología | Capa / Paquete | Propósito Principal | Responsable (S1) |
| :--- | :--- | :--- | :--- |
| **Kotlin + Coroutines / Flow** | Toda la app | Lenguaje base, programación asíncrona y flujo reactivo de datos hacia la UI. | Ambos |
| **Jetpack Compose + Material 3** | `ui/` | Construcción declarativa de las pantallas (`Login`, `Mi Viaje`, `Registrar Evento`). | Nicolás C. (M1, M2, M3) |
| **Navigation Compose** | `navigation/` | Navegación entre pantallas y protección de rutas según estado de sesión. | Nicolás C. (M1, M2, M3) |
| **Retrofit + OkHttp** | `data/remote/` | Cliente HTTP para consumir la API REST de WildFly (`/carga-uy/api/...`) e inyectar el JWT. | Nicolás C. (M1, M2) / Juan (M5, M6) |
| **Android Keystore (AES-256-GCM) + SharedPreferences** | `data/auth/` | Almacenamiento local cifrado del token JWT (`EncryptedTokenStore`) para mantener la sesión activa al cerrar la app. | Nicolás C. (M2) |
| **Room (SQLite ORM)** | `data/local/` | Base de datos relacional local en el dispositivo para persistir viajes y eventos sin conexión. | Juan (M4, M5) |
| **WorkManager** | `sync/` | Sincronización diferida y garantizada en segundo plano cuando el dispositivo recupera señal. | Juan (M6) |

---

## 2. ¿Por qué son necesarias `OkHttp`, `Room` y `WorkManager`?

El requerimiento crítico del **Frontoffice Chofer** es operar en rutas nacionales donde la conectividad móvil es intermitente o nula (**arquitectura *Offline-First***), manteniendo al mismo tiempo sesiones seguras mediante **JWT** contra el backend Jakarta EE (WildFly).

### 2.1. Retrofit y OkHttp (Comunicación REST e Interceptores)

* **¿Qué son?**
  * **Retrofit** convierte interfaces de Kotlin anotadas (`@POST("auth/login")`, `@GET("chofer/viaje-asignado")`, `@POST("chofer/eventos")`) en llamadas HTTP tipadas, serializando y deserializando JSON automáticamente.
  * **OkHttp** es el cliente HTTP subyacente que ejecuta las conexiones de red, administra timeouts y permite interceptar todas las peticiones y respuestas mediante el patrón **Interceptor**.
* **¿Por qué son indispensables en `carga.uy`?**
  1. **Inyección automática del Token (`Authorization: Bearer <token>`):** En lugar de pasar el token manualmente en cada pantalla o llamada, un `AuthInterceptor` de OkHttp lee el token almacenado y agrega la cabecera `Authorization` de forma transparente a cada petición saliente.
  2. **Manejo centralizado de expiración (`401 Unauthorized`):** Si el servidor responde `401` (`MISSING_TOKEN` o `INVALID_TOKEN`), el interceptor detecta el código HTTP, limpia la sesión local y redirige al chofer a la pantalla de Login.
  3. **Seguridad de red por entorno:** Combinado con `network_security_config.xml` y `BuildConfig.API_BASE_URL`, permite hablar por HTTP con `10.0.2.2` (WildFly en el host local / Docker) únicamente en compilaciones `debug`, exigiendo `HTTPS` en `release`.

```mermaid
sequenceDiagram
    participant UI as Pantalla / Repositorio
    participant OkHttp as OkHttp (AuthInterceptor)
    participant TokenStore as Almacenamiento Cifrado
    participant API as WildFly (/carga-uy/api)

    UI->>OkHttp: Solicita GET /chofer/viaje-asignado
    OkHttp->>TokenStore: Lee token JWT guardado
    TokenStore-->>OkHttp: "eyJhbGci..."
    OkHttp->>API: GET /chofer/viaje-asignado + Header Authorization: Bearer
    alt Token válido (200 OK)
        API-->>OkHttp: JSON del viaje asignado
        OkHttp-->>UI: Datos del viaje
    else Token vencido o inválido (401 Unauthorized)
        API-->>OkHttp: 401 INVALID_TOKEN
        OkHttp->>TokenStore: Borra token y notifica expiración
        OkHttp-->>UI: Redirige a LoginScreen
    end
```

---

### 2.2. Room (ORM sobre SQLite local)

* **¿Qué es?**
  Es la capa de abstracción oficial de Android Jetpack sobre **SQLite**. Actúa como un ORM (similar a JPA/Hibernate en el backend):
  * `@Entity`: Define las tablas locales en el teléfono (por ejemplo, `ViajeLocal` y `EventoPendiente`).
  * `@Dao` (Data Access Object): Define consultas SQL validadas en tiempo de compilación que exponen `Flow<T>` para que la interfaz de Jetpack Compose se actualice reactivamente ante cualquier cambio.
  * `@Database`: Punto de acceso a la base SQLite interna de la aplicación.
* **¿Por qué es indispensable en `carga.uy`?**
  * **Única fuente de verdad (*Single Source of Truth*):** Las pantallas de Jetpack Compose (`MiViajeScreen` y `RegistrarEventoScreen`) **nunca llaman a la API directamente**. Siempre leen y escriben a través del `TripRepository` respaldado por Room.
  * **Lectura sin señal:** Una vez que el chofer descargó su guía de viaje (`GET /api/chofer/viaje-asignado`), queda guardada en `ViajeLocal`. Si el chofer cierra la app y la vuelve a abrir en medio de la ruta sin señal (modo avión), la pantalla muestra inmediatamente los datos desde Room.
  * **Cola persistente de eventos:** Cuando el chofer registra un evento (`TRIP_START`, `PARTIAL_LOAD`, `PARTIAL_UNLOAD`, `INCIDENT`, `TRIP_END`), se inserta en la tabla `EventoPendiente` con un `UUID` generado en el teléfono (`UUID.randomUUID()`) y estado `syncState = PENDING`.

---

### 2.3. WorkManager (Sincronización en segundo plano garantizada)

* **¿Qué es?**
  Es el motor de Android Jetpack para ejecutar tareas diferibles y asíncronas en segundo plano que **tienen garantía de ejecución**, incluso si el usuario sale de la aplicación o el dispositivo se reinicia.
* **¿Por qué es indispensable en `carga.uy`?**
  * **Restricción de conectividad (`NetworkType.CONNECTED`):** Cuando el chofer guarda un evento sin conexión, el repositorio encola un `SyncWorker` en WorkManager con la condición de que haya red disponible. WorkManager no gasta batería intentando enviar sin señal; el sistema operativo lo despierta automáticamente apenas el teléfono recupera conexión 4G/Wi-Fi.
  * **Reintentos con Backoff Exponencial e Idempotencia:** Si la conexión es inestable y la petición `POST /api/chofer/eventos` falla por corte de red o timeout, `SyncWorker` devuelve `Result.retry()` y WorkManager vuelve a intentarlo más tarde enviando el **mismo UUID**. Si el servidor ya lo había procesado, responde `DUPLICATE` y la app lo marca igualmente como `SENT` sin duplicar registros en PostgreSQL.
  * **Trabajo único (`ExistingWorkPolicy`):** Evita que corran dos sincronizaciones en paralelo y garantiza que los eventos pendientes se envíen en el orden cronológico en que ocurrieron (`eventAt`).

```mermaid
flowchart TD
    subgraph UI_Layer ["Capa UI (ui/ + navigation/) — Nicolás C."]
        ViajeScreen["MiViajeScreen"]
        EventoScreen["RegistrarEventoScreen"]
    end

    subgraph Data_Layer ["Capa de Datos (data/) — Juan"]
        Repo["TripRepository"]
        RoomDB[("Room SQLite<br/>ViajeLocal + EventoPendiente")]
    end

    subgraph Sync_Layer ["Capa de Sincronización (sync/) — Juan"]
        WM["WorkManager (SyncWorker)<br/>Condición: NetworkType.CONNECTED"]
    end

    subgraph Network_Layer ["Capa de Red (Retrofit + OkHttp) — Nicolás C. / Juan"]
        HttpClient["OkHttp + AuthInterceptor (Bearer JWT)"]
    end

    subgraph Backend ["Servidor Central (WildFly)"]
        API["/carga-uy/api/chofer/*"]
    end

    EventoScreen -->|"1. registrarEvento()"| Repo
    Repo -->|"2. INSERT EventoPendiente (UUID, PENDING)"| RoomDB
    RoomDB -.->|"Flow actualiza UI (Indicador pendientes)"| ViajeScreen
    Repo -->|"3. Encola UniqueWork"| WM
    WM -->|"4. Al detectar red: lee PENDING en orden"| RoomDB
    WM -->|"5. POST /api/chofer/eventos"| HttpClient
    HttpClient -->|"HTTP / HTTPS"| API
    API -->|"6. 200 OK (CREATED / DUPLICATE)"| WM
    WM -->|"7. UPDATE syncState = SENT"| RoomDB
```

---

## 3. División de Responsabilidades y Contratos en `carga-mobile`

Para trabajar en paralelo sin conflictos de merge durante la Semana 1:

1. **Nicolás Correa (`ui/`, `navigation/` y configuración de red/login en M1–M3):**
   * Configura el esqueleto Gradle, `Retrofit + OkHttp`, `BuildConfig.API_BASE_URL` y `network_security_config.xml` (**M1**).
   * Implementa el login contra `POST /api/auth/login`, el almacenamiento cifrado del token y el `AuthInterceptor` que adjunta `Authorization: Bearer <token>` y maneja respuestas `401` (**M2**).
   * Construye las pantallas `MiViajeScreen` y `RegistrarEventoScreen` consumiendo únicamente la interfaz `TripRepository` (**M3**).
2. **Juan (`data/` y `sync/` en M4–M6):**
   * Implementa las entidades `ViajeLocal` y `EventoPendiente`, los DAOs de **Room** y sus tests (**M4**).
   * Conecta `TripRepository` para que sea *offline-first* contra Room y refresque desde `GET /api/chofer/viaje-asignado` (**M5**).
   * Implementa `SyncWorker` con **WorkManager** contra `POST /api/chofer/eventos` garantizando idempotencia por `UUID` (**M6**).

---

## 4. Documentación Relacionada

* [Estructura del Componente Móvil (`docs/TREE_MOBILE.md`)](TREE_MOBILE.md)
* [Contrato de Autenticación JWT (`docs/auth.md`)](auth.md)
* [Especificación de API del Módulo Chofer (`docs/api/chofer.md`)](api/chofer.md)
* [Brief S1 — Nicolás Correa (`docs/briefs/semana-01/nicolas-correa.md`)](briefs/semana-01/nicolas-correa.md)
* [Brief S1 — Juan (`docs/briefs/semana-01/juan.md`)](briefs/semana-01/juan.md)
