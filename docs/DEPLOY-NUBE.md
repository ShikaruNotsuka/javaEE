# Despliegue en la nube (Antel Elastic Cloud)

> A2 (base), A4 (mocks) · Responsable: Nicolás Hernández · con A1, A3, A5 y A6 (Juan)
> Estado: **desplegado** en el entorno `carga-uy-tsi` (Antel Elastic Cloud / Jelastic) desde el 13/11. Base y mocks: AN1 (Nicolás H). `carga-app`: AN3 (Juan).

## 1. Qué se despliega

En la nube son **3 servicios**. RabbitMQ (`carga-broker`) **no** se despliega: ningún código lo usa, porque el tracking va por la cola JMS de WildFly (ver `docs/adr/mensajeria-jms-vs-rabbitmq.md`).

```text
            internet (HTTPS)
                  │
                  ▼  :8080
          ┌───────────────┐      red interna      ┌──────────────────┐
          │   carga-app   │ ────────────────────► │   carga-mocks    │  :8081
          │ WildFly + EAR │   BALANZAS_URL        │ balanza/tracking │
          └───────┬───────┘                       │       /pdi       │
                  │ DB_*                           └──────────────────┘
                  ▼  :5432
          ┌───────────────┐
          │  PostgreSQL   │  sin acceso público
          └───────────────┘
```

| Servicio | Imagen | Puerto interno | ¿Público? |
|---|---|---|---|
| PostgreSQL 16 | Nodo certificado de Jelastic, PostgreSQL 16.15 (`node6366`) | 5432 | **No**: solo desde `carga-app`, por la red interna |
| `carga-app` | `nicohm/carga-app:<tag>` (Docker Hub, privada; base Ubuntu, porque Jelastic no acepta imágenes Red Hat UBI) | 8080 | **Sí**, por HTTPS a través del balanceador compartido (`https://carga-uy-tsi.web.elasticloud.uy`). El 9990 (consola de WildFly) **nunca** |
| `carga-mocks` | `nicohm/carga-mocks:<tag>` (Docker Hub, pública), nodo `node6368` | 8081 | **No**: solo desde `carga-app`, por la red interna |
| MongoDB | Nodo certificado de Jelastic, 4.0.2 (`node6367`) | 27017 | **No**. Reservado para una funcionalidad futura; hoy no lo usa el código |

## 2. Antes de empezar

- [ ] La imagen de los mocks está publicada (`docker pull nicohm/carga-mocks:1.0` funciona desde otra PC).
- [ ] La imagen de `carga-app` está publicada (A1).
- [ ] `main` pasa todas las pruebas y levanta en Docker local.
- [ ] Se generaron **secretos nuevos** para la nube (nunca los de desarrollo):
  - contraseña del usuario de la base;
  - `JWT_SECRET` (mínimo 32 caracteres);
  - contraseña inicial del administrador (`BOOTSTRAP_ADMIN_PASSWORD`, mínimo 8).

  Para generarlos en PowerShell:
  ```powershell
  $b = New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
  ```
  Se guardan **solo** en el panel de Antel (o en un gestor de contraseñas del equipo), nunca en Git.

## 3. Paso 1: la base (A2)

1. Crear el entorno en el panel (**Nuevo entorno** → pestaña de imágenes personalizadas) con un nodo **PostgreSQL 16** certificado, sin IP pública. Jelastic manda por mail las credenciales del administrador (`webadmin`); a veces llegan a Spam. Si no llegan: nodo → ⚙ → **Restablecer la contraseña**.
2. Crear un usuario propio para la aplicación, que no sea el administrador de la base:
   ```sql
   create role carga_app login password '<contraseña generada>';
   create database carga owner carga_app;
   ```
  Se puede ejecutar desde **phpPgAdmin**, que se abre en `https://node6366-carga-uy-tsi.web.elasticloud.uy/`, con el usuario `webadmin`. `CREATE DATABASE` va en una ejecución aparte, porque no puede ir junto con otra sentencia.
3. Restringir el acceso: el nodo **no tiene IP pública ni endpoints**. `carga-app` lo alcanza por la red interna del entorno, con el host `node6366-carga-uy-tsi.web.elasticloud.uy:5432` (dentro del entorno resuelve a la IP privada).
4. Aplicar las migraciones, en orden, con `scripts/migrate-db.ps1`:
   ```powershell
   # Primero ver qué se va a aplicar
   powershell -ExecutionPolicy Bypass -File scripts/migrate-db.ps1 -DbHost <host> -DbName carga -DbUser carga_app -DryRun
   # Aplicar (pide la contraseña)
   powershell -ExecutionPolicy Bypass -File scripts/migrate-db.ps1 -DbHost <host> -DbName carga -DbUser carga_app
   ```
   El script lleva la cuenta en la tabla `schema_migrations`: correrlo de nuevo solo aplica las migraciones nuevas.
   **Desde dónde se corre:** como la base no es accesible desde afuera, se abre un **endpoint temporal** solo mientras se migra:
   1. Entorno → **Ajustes** → **Endpoints** → **Añadir**: nodo PostgreSQL, puerto privado `5432`, TCP. Antel asigna un puerto público (por ejemplo, `11017`).
   2. Correr el script contra ese puerto, sin SSL (el nodo certificado no lo trae activado):
      ```powershell
      powershell -ExecutionPolicy Bypass -File scripts/migrate-db.ps1 -DbHost node6366-carga-uy-tsi.web.elasticloud.uy -DbPort <puerto público> -DbName carga -DbUser carga_app -SslMode disable
      ```
   3. **Borrar el endpoint** apenas termina. Mientras está abierto, la base queda expuesta a internet: la contraseña no viaja en texto plano (PostgreSQL 16 usa SCRAM), pero los datos sí.

   Requiere Docker Desktop abierto (el script usa `psql` desde la imagen `postgres:16-alpine`). Si aparece `could not translate host name`, es un fallo momentáneo de DNS de Docker: reintentar.
5. **Desactivar los usuarios demo.** La migración `000002` crea `responsable@demo.carga.uy` y `chofer@demo.carga.uy` con la contraseña pública `Demo1234`. En phpPgAdmin, con la base `carga` elegida → **SQL**, ejecutar el contenido de `scripts/disable-demo-users.sql`.
6. **No** correr nada de `scripts/dev/` (datos de prueba, admin demo, nodos de prueba).

## 4. Paso 2: los mocks (A4)

1. Agregar al entorno una capa **Docker Image** con la imagen `nicohm/carga-mocks:<tag>` (pública, sin credenciales), **separada** de `carga-app`, para poder simular su caída sin afectar al central.
2. Variables (todas opcionales):

   | Variable | Valor | Para qué |
   |---|---|---|
   | `MOCKS_PORT` | `8081` (por defecto) | Puerto en el que escucha |
   | `SCALE_UNIT` | `tons` (por defecto) | Unidad de los pesajes |
   | `SCALE_DELAY_MS`, `SCALE_ERROR_RATE` | `0` | Demoras y errores simulados de la balanza |
   | `CENTRAL_TRACKING_URL` | `http://<host interno de carga-app>:8080/carga-uy/api/nodos/tracking/posiciones` | Adónde manda las posiciones el simulador |
   | `TRACKING_NODE_CREDENTIAL` | `<id>.<secreto>` del nodo TRACKING creado en la nube con `POST /admin/nodos` (**nunca** la de `seed-nodes.sql`) | Credencial del nodo (CU-14) |
   | `SCALE_CLIENT_KEY` | La misma clave que tiene `carga-app` | Clave del central ante las balanzas (N9) |
   | `TRACKING_AUTO_START` | `false` | Si el simulador de tracking arranca solo |

3. **Host interno** de los mocks: `node6368-carga-uy-tsi.web.elasticloud.uy`. `carga-app` lo usa en `BALANZAS_URL=http://node6368-carga-uy-tsi.web.elasticloud.uy:8081`.

## 5. Paso 3: carga-app (A3)

Variables del contenedor:

| Variable | Valor | Obligatoria |
|---|---|---|
| `DB_HOST` | `node6366-carga-uy-tsi.web.elasticloud.uy` (host interno de la base) | Sí |
| `DB_PORT` | `5432` | Sí |
| `DB_NAME` | `carga` | Sí |
| `DB_USER` | `carga_app` | Sí |
| `DB_PASSWORD` | La generada en el paso 1 | Sí |
| `DB_SSLMODE` | `disable`: la conexión va solo por la red interna del entorno | Sí |
| `JWT_SECRET` | La generada (no la de desarrollo) | **Sí**: sin ella, el login responde 500 |
| `BALANZAS_URL` | `http://node6368-carga-uy-tsi.web.elasticloud.uy:8081` (host interno de carga-mocks) | **Sí**: si falta, usa `http://localhost:8081`, que en la nube no existe |
| `BOOTSTRAP_ADMIN_EMAIL` | El email del primer administrador | Solo para el primer arranque |
| `BOOTSTRAP_ADMIN_NATIONAL_ID` | Su cédula | Solo para el primer arranque |
| `BOOTSTRAP_ADMIN_PASSWORD` | La generada | Solo para el primer arranque. **Vaciarla después** |
| `OIDC_ISSUER`, `OIDC_CLIENT_ID`, `OIDC_CLIENT_SECRET`, `OIDC_REDIRECT_URI` | Los del realm `carga-uy` del Keycloak de Antel (KC-AN). `OIDC_REDIRECT_URI` es `https://<carga-app>/carga-uy/api/auth/gubuy/callback` | Solo para CU-01 (ingreso con Keycloak) |
| `ROUTING_URL` | `https://router.project-osrm.org` (por defecto) | No: ruteo OSRM para el desvío de ruta (CU-18c) |
| `IDE_GEOCODE_URL` | `https://direcciones.ide.uy/api/v1/geocode/direcUnica` (por defecto) | No: geocodificación de origen y destino (CU-18c) |

`MOCKS_HOST`, `MOCKS_PORT`, `BROKER_HOST` y `BROKER_PORT` aparecen en el compose, pero el código no las usa: no hace falta cargarlas.

Puertos: el balanceador compartido de Antel publica la app por HTTPS en `https://carga-uy-tsi.web.elasticloud.uy`. Para que mande el tráfico al puerto de WildFly, el nodo necesita la variable `JELASTIC_EXPOSE=8080`. El **9990** no se publica.

## 6. Verificación (criterio de terminado)

```powershell
$base = "https://<dominio de carga-app>/carga-uy/api"

# 1. La aplicación y la base están conectadas
Invoke-RestMethod "$base/health"                                    # status UP, database UP

# 2. El bootstrap creó al administrador (A2)
# En el panel: nodo de carga-app → ícono de registros (Log) → server.log, y buscar "Bootstrap"
$adm = (Invoke-RestMethod -Method Post "$base/auth/login" -ContentType 'application/json' `
         -Body '{"email":"<admin>","password":"<contraseña>"}').token
#    → después, vaciar BOOTSTRAP_ADMIN_PASSWORD y reiniciar carga-app

# 3. Los usuarios demo no entran (401 ACCOUNT_DISABLED)
try { Invoke-RestMethod -Method Post "$base/auth/login" -ContentType 'application/json' `
        -Body '{"email":"chofer@demo.carga.uy","password":"Demo1234"}' } catch { $_.ErrorDetails.Message }

# 4. El central consulta la balanza del mock (A4)
Invoke-RestMethod "$base/balanzas/pesajes?licensePlate=ATP%201234" -Headers @{ Authorization = "Bearer $adm" }

# 5. Caída simulada: activarla desde el panel del mock (/balanza) y repetir el paso 4.
#    El central tiene que seguir respondiendo (modo degradado), sin error 500.
```

## 7. Actualizaciones

| Qué cambió | Qué hacer |
|---|---|
| Una migración nueva en `main` | Correr `scripts/migrate-db.ps1`: aplica solo las nuevas |
| El código de los mocks | `docker build -t nicohm/carga-mocks:<versión nueva> mocks` + `docker push`, y cambiar la imagen en el panel |
| El código de `carga-app` | Publicar una imagen nueva (A1) y cambiarla en el panel |

Versiones desplegadas (mantener al día):

| Servicio | Versión | Fecha | Quién |
|---|---|---|---|
| carga-mocks | `1.0` | | |
| carga-app | | | |
| Migraciones aplicadas | hasta `000006` | | |

## 8. Seguridad (repasar antes de la demo)

- [ ] HTTPS activo en `carga-app` (contraseñas, JWT y credenciales viajan en headers y cuerpos).
- [ ] La base no es accesible desde internet.
- [ ] El puerto 9990 (consola de WildFly) no está publicado.
- [ ] Secretos generados para la nube, guardados fuera de Git.
- [ ] Usuarios demo desactivados y ningún script de `scripts/dev/` ejecutado.
- [ ] `BOOTSTRAP_ADMIN_PASSWORD` vaciada después del primer arranque.