# Estructura del Componente Móvil (`carga-mobile`) - carga.uy

Este documento detalla la estructura del proyecto móvil Android (**Frontoffice Chofer**), construido con **Kotlin**, **Gradle (Kotlin DSL + Version Catalog)**, **Jetpack Compose**, **Retrofit/OkHttp**, **Room** y **WorkManager** sobre **Android 15 (API 35)**, conectándose al entorno contenerizado de **Docker Compose** o a una instancia local de **WildFly**.

> Para conocer en detalle qué hace cada tecnología del stack (`OkHttp`, `Room`, `WorkManager`) y cómo se integran en la arquitectura *Offline-First*, ver [`docs/TECNOLOGIAS_MOBILE.md`](TECNOLOGIAS_MOBILE.md).

## Árbol de Directorios (`carga-mobile/`)

```text
carga_uy_g1_2026/
├── docs/
│   ├── TREE_MOBILE.md                      # Este documento
│   └── TECNOLOGIAS_MOBILE.md               # Explicación del stack móvil y arquitectura offline-first
└── carga-mobile/                           # Proyecto Android (fuera del reactor Maven)
    ├── .gitignore                          # Ignora build/, .gradle/, local.properties, *.apk
    ├── settings.gradle.kts                 # Define rootProject "carga-mobile" e incluye ":app"
    ├── build.gradle.kts                    # Plugins raíz (Android Application, Kotlin, Compose)
    ├── gradle.properties                   # Configuración JVM y AndroidX
    ├── gradle/
    │   ├── libs.versions.toml              # Catálogo centralizado de versiones (Kotlin 2.0 + Compose BOM)
    │   └── wrapper/
    │       └── gradle-wrapper.properties   # Versión fija de Gradle (8.9)
    └── app/
        ├── build.gradle.kts                # SDK 35 (Android 15), BuildConfig (API_BASE_URL), Compose y Retrofit/OkHttp
        ├── proguard-rules.pro              # Reglas para compilación de release
        ├── src/debug/
        │   └── res/xml/
        │       └── network_security_config.xml  # Solo en debug: permite HTTP hacia 10.0.2.2 (WildFly / Docker local)
        └── src/main/
            ├── AndroidManifest.xml         # Permisos de red, MainActivity y networkSecurityConfig
            ├── res/
            │   ├── values/
            │   │   └── strings.xml         # Nombre de la app (carga.uy Chofer)
            │   └── xml/
            │       └── network_security_config.xml  # En producción (release): bloquea todo HTTP (solo HTTPS)
            └── java/uy/cargauy/mobile/
                ├── CargaUyApp.kt           # Clase Application de Android (inicializa AppContainer)
                ├── MainActivity.kt         # Activity principal con setContent { CargaUyNavHost() }
                ├── di/                     # [Inyección de Dependencias]
                │   └── AppContainer.kt     # Ensambla TokenStore, AuthRepository, Retrofit/OkHttp y TripRepository
                ├── navigation/             # [UI/Navegación]
                │   ├── AppRoutes.kt        # Constantes de rutas (login, mi_viaje, registrar_evento)
                │   └── CargaUyNavHost.kt   # NavHost con persistencia de sesión y redirección ante 401
                ├── ui/                     # [Pantallas Jetpack Compose]
                │   ├── theme/
                │   │   └── Theme.kt        # Tema Material 3 institucional
                │   ├── login/
                │   │   └── LoginScreen.kt  # Pantalla de acceso del Chofer contra POST /api/auth/login (M2)
                │   ├── trip/
                │   │   └── MiViajeScreen.kt         # Consulta de Guía, Vehículo e indicador sin conexión / pendientes (M3)
                │   └── event/
                │       └── RegistrarEventoScreen.kt # Botones dinámicos por estado, volumen/descripción y foto deshabilitada (M3)
                ├── data/                   # [Capa de Datos, Autenticación y Red]
                │   ├── auth/
                │   │   ├── TokenStore.kt            # TokenStore + EncryptedTokenStore con AndroidKeyStore AES-256-GCM (M2)
                │   │   └── AuthRepository.kt        # Login contra /api/auth/login, validación de rol DRIVER y logout (M2)
                │   ├── remote/
                │   │   ├── AuthApi.kt               # Interfaz Retrofit para /auth/login y /auth/me + DTOs
                │   │   └── ApiFactory.kt            # Cliente OkHttp + AuthInterceptor (Bearer JWT + manejo de 401)
                │   ├── model/
                │   │   └── TripModels.kt            # Modelos de dominio (AssignedTrip, TripEventRecord con UUID, SyncStatus)
                │   └── repository/
                │       ├── EventValidator.kt        # Validación local de transiciones de estado y volúmenes
                │       └── TripRepository.kt        # Interfaz con Kotlin Flow + implementación en memoria
                └── sync/                   # [Contrato de Sincronización]
                    ├── EventSyncScheduler.kt        # Interfaz para encolado de eventos pendientes
                    └── SyncStatusStore.kt           # Estado persistido de última sincronización
```

---

## Integración con Docker Compose

El backend de `carga.uy` corre contenerizado en Docker Compose (`scripts/docker-start.ps1`):

```mermaid
flowchart LR
    subgraph Emulator ["Android Emulator (API 35)"]
        UI["Jetpack Compose UI<br/>(ui/ + navigation/)"]
        Repo["TripRepository<br/>(data/ + sync/)"]
        UI --> Repo
    end

    subgraph DockerHost ["Host Windows (Docker Compose)"]
        WildFly["carga-app :8080<br/>/carga-uy/api/..."]
        Postgres["carga-db :5432<br/>PostgreSQL 16"]
        WildFly --> Postgres
    end

    Repo -->|"http://10.0.2.2:8080/carga-uy/api/"| WildFly
```

1. **Dirección de red del Emulador (`10.0.2.2`):** En el emulador de Android (AVD), la IP `10.0.2.2` enruta directamente al `localhost` de la máquina anfitriona donde Docker publica el contenedor `carga-app` en el puerto `8080`.
2. **Seguridad de Red (`network_security_config.xml`):** Por defecto bloquea todo tráfico HTTP en texto plano (`cleartextTrafficPermitted="false"`), cumpliendo con el requisito no funcional de usar HTTPS en producción, y habilita una única excepción explícita para `10.0.2.2` durante el desarrollo local.

---

## Nota sobre evolución a Kotlin Multiplatform (KMP / iOS)

La separación actual en paquetes (`ui/`, `navigation/`, `data/`, `sync/`) usando **únicamente tipos puros de Kotlin y `kotlinx.coroutines.flow.Flow`** en `data/` permite migrar a **Kotlin Multiplatform (KMP)** o **Compose Multiplatform** para soportar iOS con cambios mínimos:
- Lo que hoy está en `app/src/main/java/uy/cargauy/mobile/` pasaría a `composeApp/src/commonMain/kotlin/uy/cargauy/mobile/`.
- Las configuraciones específicas de Android (`AndroidManifest.xml`, `MainActivity.kt`, `network_security_config.xml`) quedarían en `androidMain/`, y se agregaría `iosMain/` para el punto de entrada de iOS (`MainViewController.kt`).
