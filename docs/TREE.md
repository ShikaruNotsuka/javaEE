# Estructura del Repositorio - carga.uy (Grupo 1 - 2026)

Este documento detalla el árbol de directorios del monorepo, la responsabilidad de cada módulo y cómo se organizan los componentes de la plataforma.

```text
carga_uy_g1_2026/
├── .github/                      # Automatizaciones e integración continua (CI)
│   └── workflows/
│       └── build.yml             # Workflow de compilación y verificación
├── carga-common/                 # Módulo de Contratos y DTOs compartidos
│   ├── src/main/java/            # Interfaces de servicios y modelos comunes
│   └── pom.xml
├── carga-ejb/                    # Módulo de Lógica de Negocio y Persistencia
│   ├── src/main/java/            # Enterprise Java Beans (EJB) y entidades JPA
│   ├── src/main/resources/       # META-INF/persistence.xml (JNDI CargaDS)
│   └── pom.xml
├── carga-web/                    # Módulo Web y APIs REST (WAR)
│   ├── src/main/java/            # Recursos JAX-RS (/api/...) y filtros de seguridad
│   ├── src/main/webapp/          # Frontend Web (HTML, CSS, JavaScript)
│   │   ├── assets/               # Recursos estáticos globales (css, js, imagenes)
│   │   ├── frontoffice/          # Portales Frontoffice
│   │   │   ├── ciudadanos/       # Portal para responsables de empresas de carga
│   │   │   └── funcionarios/     # Portal para funcionarios del MTOP (fiscalización)
│   │   ├── backoffice/           # Portales Backoffice
│   │   │   ├── autoridades/      # Portal gerencial de autoridades (dashboard/reportes)
│   │   │   └── administradores/  # Portal de administración (usuarios, roles, reglas)
│   │   └── index.html            # Landing / Acceso principal
│   └── pom.xml
├── carga-ear/                    # Módulo de Empaquetado Enterprise Archive (EAR)
│   ├── pom.xml                   # Empaqueta common + ejb + web (contexto /carga-uy)
│   └── target/                   # Artefacto final generado (carga-ear.ear)
├── carga-mobile/                 # App Android del Chofer (Gradle, fuera del reactor Maven)
│   ├── app/                      # Código Kotlin (ui/, navigation/, data/, sync/)
│   ├── gradle/                   # Version Catalog (libs.versions.toml) y Wrapper
│   ├── build.gradle.kts
│   └── settings.gradle.kts
├── mocks/                        # Simulador de Nodos Periféricos y Sistemas Externos
│   ├── Dockerfile                # Imagen ligera en Python 3.11 Alpine
│   └── server.py                 # Mock de Balanzas (pesajes) y PDI DNIC (SOAP)
├── supabase/                     # Migraciones SQL de PostgreSQL
│   └── migrations/               # Scripts SQL versionados (ejecutados en carga-db)
│       └── 20261010_000001_initial_schema.sql
├── wildfly/                      # Configuración del Servidor de Aplicaciones
│   ├── configure-datasource.cli        # Script CLI para WildFly en host local
│   ├── docker-configure-datasource.cli # Script CLI para WildFly dentro de Docker
│   ├── module-postgresql.xml           # Definición del módulo JDBC PostgreSQL
│   └── repair-stale-deployments.cli    # Mantenimiento de despliegues locales
├── scripts/                      # Scripts de Automatización y Despliegue
│   ├── docker-start.ps1          # Inicia stack Docker completo en Windows
│   ├── docker-stop.ps1           # Detiene stack Docker en Windows
│   ├── docker-start.sh           # Inicia stack Docker completo en Linux/macOS
│   ├── docker-stop.sh            # Detiene stack Docker en Linux/macOS
│   ├── deploy.ps1                # Despliegue manual local a WildFly
│   ├── setup-wildfly.ps1         # Configuración inicial de WildFly local
│   └── start-wildfly.ps1         # Inicio de WildFly local
├── docs/                         # Documentación técnica, arquitectura y briefs
│   ├── TREE.md                   # Este archivo (árbol general del repositorio)
│   ├── TREE_MOBILE.md            # Estructura detallada de carga-mobile
│   ├── TECNOLOGIAS_MOBILE.md     # Stack móvil (Room, OkHttp/Retrofit, WorkManager)
│   ├── architecture.md           # Decisiones de diseño y arquitectura inicial
│   ├── auth.md                   # Contrato de autenticación JWT
│   ├── tracking-messaging.md     # Spike comparativo de mensajería para tracking
│   ├── api/
│   │   └── chofer.md             # Especificación de endpoints REST del chofer
│   └── briefs/                   # Planificación semanal por integrante
│       └── semana-01/
├── Dockerfile                    # Multi-stage build para carga-app (Maven + WildFly 41 EE 10)
├── docker-compose.yml            # Orquestación de app, db, broker y mocks
├── .dockerignore                 # Exclusiones de contexto para el build Docker
├── .env.example                  # Plantilla de variables de entorno
├── pom.xml                       # POM Reactor raíz (Maven multimódulo)
├── README.md                     # Documentación principal del proyecto
└── CONTRIBUTING.md               # Pautas de contribución y ramas
```

---

## Responsabilidad de los Módulos del Reactor Maven

| Módulo | Tipo | Responsabilidad |
|---|---|---|
| **`carga-common`** | JAR | Contratos, interfaces remotas/locales, DTOs y utilidades comunes. No contiene lógica de persistencia. |
| **`carga-ejb`** | EJB-JAR | Lógica de negocio, servicios transaccionales, entidades JPA y validaciones de autorización por rol. |
| **`carga-web`** | WAR | Endpoints REST (`/api/...`), filtros de autenticación/autorización y vistas HTML/JS para Frontoffice y Backoffice. |
| **`carga-ear`** | EAR | Empaqueta `common`, `ejb` y `web` en un único artefacto desplegable en WildFly bajo el contexto `/carga-uy`. |

---

## Contenedores en Docker Compose

```mermaid
flowchart LR
    subgraph Host ["Host / Cliente"]
        Browser["Navegador Web / Postman"]
        Mobile["App Android Chofer"]
    end

    subgraph DockerNet ["Red Docker: carga-net"]
        App["carga-app :8080<br/>WildFly 41 EE 10 + EAR"]
        DB["carga-db :5432<br/>PostgreSQL 16"]
        Broker["carga-broker :5672 / :15672<br/>RabbitMQ"]
        Mocks["carga-mocks :8081<br/>Balanzas & PDI SOAP"]

        App -->|JDBC CargaDS| DB
        App -->|JMS / AMQP| Broker
        App -->|SOAP / REST| Mocks
    end

    Browser -->|HTTP 8080| App
    Mobile -->|REST 8080| App
```

1. **`carga-app`**: Servidor de aplicaciones WildFly 41 (distribución Jakarta EE 10) que corre el EAR del Componente Central.
2. **`carga-db`**: Base de datos relacional PostgreSQL 16 con las migraciones iniciales aplicadas automáticamente en el arranque.
3. **`carga-broker`**: Broker RabbitMQ para la ingesta y amortiguación de eventos continuos de tracking GPS.
4. **`carga-mocks`**: Mock de servicios externos para simular respuestas de peajes/balanzas y de la Plataforma de Interoperabilidad (PDI), permitiendo probar modos degradados y resiliencia.
