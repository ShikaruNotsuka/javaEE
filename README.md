# carga.uy - Grupo 1 (2026)

Repositorio del laboratorio de **TSI-JEE**.

El proyecto se organiza como un **monorepo Maven multimódulo** para que frontend Web, lógica de negocio, empaquetado EAR, configuración de WildFly y esquema de la base evolucionen juntos.

## Estructura

```text
carga_uy_g1_2026/
├── carga-common/        # Contratos/clases compartidas
├── carga-ejb/           # Lógica de negocio, JPA y EJB
├── carga-web/           # Frontoffice/backoffice Web y API REST
├── carga-ear/           # Empaquetado EAR para WildFly
├── carga-mobile/        # App Android del Chofer (Gradle + Jetpack Compose)
├── mocks/               # Simulador de Balanzas y PDI SOAP
├── supabase/migrations/ # Migracion de la base SQL de PostgreSQL
├── wildfly/             # Configuración del datasource
├── scripts/             # Setup y deploy local / Docker
├── docs/                # Documentación técnica, APIs y arquitectura
└── .github/workflows/   # CI
```

### Documentación (`docs/`)

- [Árbol general del repositorio (`docs/TREE.md`)](docs/TREE.md)
- [Arquitectura inicial (`docs/architecture.md`)](docs/architecture.md)
- [API de Autenticación JWT (`docs/auth.md`)](docs/auth.md)
- [API del Módulo Chofer (`docs/api/chofer.md`)](docs/api/chofer.md)
- [Estructura del Componente Móvil (`docs/TREE_MOBILE.md`)](docs/TREE_MOBILE.md)
- [Tecnologías del Componente Móvil (`docs/TECNOLOGIAS_MOBILE.md`)](docs/TECNOLOGIAS_MOBILE.md)
- [Spike de Mensajería y Tracking (`docs/tracking-messaging.md`)](docs/tracking-messaging.md)

## Requisitos

- Git
- JDK 21 o superior
- Maven 3.9+
- WildFly 41, distribución Jakarta EE 10 (`wildfly-ee-10-41.0.0.Final`), la misma que usa la imagen Docker
- Docker Desktop (para el entorno recomendado, sección 7)

El proyecto compila con `--release 21`, por lo que también puede construirse teniendo instalado JDK 24.

## 1. Clonar

```bash
git clone https://github.com/ltfb/carga_uy_g1_2026.git
cd carga_uy_g1_2026
```

## 2. Configurar variables locales

En Windows:

```powershell
Copy-Item .env.example .env
```

Editar `.env`. Con Docker, los valores por defecto de la base ya funcionan; para WildFly local, revisar las variables `WILDFLY_DB_*` (sección 4).

> Nunca commitear `.env`, contraseñas, claves ni otros secretos.

Completar `JWT_SECRET` con una clave propia (ver `.env.example`). Es obligatoria: sin ella el compose no arranca.

## 3. Crear el esquema de la base

El esquema está versionado en `supabase/migrations/`: archivos SQL estándar de PostgreSQL, que se aplican **en orden**.

- **Con Docker** se aplican solos al crear la base (ver "Migraciones nuevas" en la sección 7).
- **Con WildFly local**, ejecutarlos en orden contra tu PostgreSQL. Por ejemplo, con `psql`:

```powershell
Get-ChildItem supabase/migrations/*.sql | Sort-Object Name |
  ForEach-Object { psql -h localhost -U postgres -d postgres -f $_.FullName }
```

## 4. Configurar WildFly

Definir `WILDFLY_HOME` y las variables de `WILDFLY_DB_*` en `.env`. Luego ejecutar:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/setup-wildfly.ps1
```

El script:

1. lee `.env`;
2. obtiene el driver JDBC de PostgreSQL con Maven;
3. lo instala como módulo de WildFly;
4. crea el datasource `java:jboss/datasources/CargaDS`;
5. prueba la conexión contra la base.

La contraseña queda referenciada mediante variable de entorno; no se guarda en Git.

## 5. Compilar

```bash
./mvnw clean verify
```

En Windows:

```powershell
.\mvnw.cmd clean verify
```

El EAR queda en:

```text
carga-ear/target/carga-ear.ear
```

## 6. Desplegar

Con `WILDFLY_HOME` configurado:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/deploy.ps1
```

Iniciar WildFly leyendo las variables de `.env`:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/start-wildfly.ps1
```

Si el puerto 8080 ya esta ocupado, iniciar con offset:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/start-wildfly.ps1 -PortOffset 1
```

Después de iniciar WildFly, probar:

```text
http://localhost:8080/carga-uy/api/health
```

Con `-PortOffset 1`, probar:

```text
http://localhost:8081/carga-uy/api/health
```

Una respuesta `{"status":"UP","database":"UP"}` confirma que el WAR, el EJB, el datasource y la base están conectados.

## 7. Ejecución contenerizada con Docker (Recomendado)

Para ser mas rapido, docker no ejecuta los test. Previo a levantar los contenedores, compilar para testear:
.\mvnw.cmd clean verify

Para levantar el entorno completo (`carga-app`, `carga-db`, `carga-broker` y `carga-mocks`) con un único comando:

En Windows (PowerShell):

```powershell
powershell -ExecutionPolicy Bypass -File scripts/docker-start.ps1
```

En Linux / macOS:

```bash
./scripts/docker-start.sh
```

O directamente mediante Docker Compose:

```bash
docker compose up -d --build
```

### Servicios disponibles

| Servicio | Contenedor | URL / Puerto (por defecto) | Variable del puerto | Descripción |
|---|---|---|---|---|
| Frontoffice & Backoffice | `carga-app` | http://localhost:8080/carga-uy/ | `APP_HTTP_PORT` | Aplicación Web (WildFly 41 EE 10) |
| Healthcheck API | `carga-app` | http://localhost:8080/carga-uy/api/health | `APP_HTTP_PORT` | Verificación de estado y BD |
| Consola WildFly | `carga-app` | http://127.0.0.1:9990/ | `APP_MGMT_PORT` | Gestión administrativa (solo desde la propia PC) |
| Broker de Mensajería | `carga-broker` | http://localhost:15672/ | `BROKER_UI_HOST_PORT` | RabbitMQ Management (admin/admin) |
| Mocks Balanzas & PDI | `carga-mocks` | http://localhost:8081/health | `MOCKS_HOST_PORT` | Simulador de nodos periféricos |
| Base de Datos Local | `carga-db` | `localhost:5432` | `DB_HOST_PORT` | PostgreSQL 16 con migraciones iniciales |

### Puertos ocupados

Si algún puerto ya está en uso en tu PC (otro proyecto en Docker, un PostgreSQL instalado), cambialo en `.env`. Por ejemplo:

```dotenv
APP_HTTP_PORT=8280
DB_HOST_PORT=5433
```

`DB_HOST_PORT` es el puerto publicado en tu PC. `DB_PORT` es el puerto al que se conecta WildFly y normalmente queda en `5432`.

### Usar otra base PostgreSQL

Para que `carga-app` use una base externa (por ejemplo, la de Antel), completar las variables `DB_*` de `.env` con sus datos y, si la base exige cifrado, `DB_SSLMODE=require`. Las variables `WILDFLY_DB_*` solo las usan los scripts de WildFly local, no Docker.

### Migraciones nuevas

PostgreSQL ejecuta `supabase/migrations/` **solo la primera vez**, cuando crea el volumen `carga_db_data`. Para aplicar migraciones nuevas en la base local hay que recrearla, lo que **borra los datos locales**:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/docker-stop.ps1 -Volumes
powershell -ExecutionPolicy Bypass -File scripts/docker-start.ps1
```

Para detener todos los contenedores:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/docker-stop.ps1
```

## Flujo de trabajo

- `main`: versión estable.
- Una rama por tarea: `feature/... `, `fix/...`, `docs/...`.
- Pull Request antes de integrar cambios importantes.
- No subir `target/`, configuraciones de IDE ni secretos.

Ver [CONTRIBUTING.md](CONTRIBUTING.md).
