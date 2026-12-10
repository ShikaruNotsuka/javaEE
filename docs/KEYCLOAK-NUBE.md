# Keycloak en Antel (KC-AN)

Cómo pasa Keycloak del `docker compose` local a la nube de Antel, y cómo se administran los usuarios que ingresan a carga.uy con Keycloak (CU-01).

> Las contraseñas y secretos **no van en este documento ni en Git**. Se guardan en el panel de Antel (variables de cada nodo) o en el gestor de contraseñas del equipo.

## 1. Local vs. nube

| | Local (`docker compose`) | Antel |
|---|---|---|
| Imagen | `quay.io/keycloak/keycloak:26.0.7` | `nicohm/carga-keycloak:<tag>` (misma versión, con el realm adentro) |
| Modo | `start-dev` | `start` (producción) |
| Base de datos | Interna (H2), se pierde al recrear el contenedor | PostgreSQL: base `keycloak` en el nodo **6366**, usuario `keycloak` |
| Realm | Montado desde `keycloak/realm-carga-uy.json` y **reimportado en cada arranque** | Copiado dentro de la imagen e importado **solo la primera vez** (si ya existe en la base, no se pisa) |
| HTTPS | No | Lo pone el balanceador de Antel; Keycloak recibe HTTP en el 8080 |
| URL pública (navegador) | `http://localhost:8090` | `https://node6432-carga-uy-tsi.web.elasticloud.uy` |
| URL que usa carga-app | `http://carga-keycloak:8080` | `http://node6432-carga-uy-tsi.web.elasticloud.uy:8080` (red interna) |
| Consola de admin | `admin` / contraseña de desarrollo | Usuario y contraseña propios (variables del nodo) |

### Por qué carga-app usa la URL interna

Dentro del ambiente de Antel, `node6432-carga-uy-tsi.web.elasticloud.uy` resuelve a la **IP privada** del nodo, no al balanceador. Si carga-app usara `https://node6432-…` (puerto 443), llegaría directo al contenedor, que solo escucha HTTP en el 8080, y la conexión se rechazaría (`ConnectException` al leer el discovery).

Por eso:

- **carga-app → Keycloak** (discovery, token, userinfo): `http://node6432-…:8080`, por la red interna. Es el mismo patrón que `BALANZAS_URL`.
- **Navegador → Keycloak** (pantalla de login): `https://node6432-…`, por el balanceador.

`KC_HOSTNAME_BACKCHANNEL_DYNAMIC=true` hace que el discovery pedido por la URL interna devuelva los endpoints de servidor a servidor en la URL interna, pero el `authorization_endpoint` (al que va el navegador) en la URL pública. Es lo mismo que hace el compose en local.

## 2. Imagen

`keycloak/Dockerfile`:

```dockerfile
FROM quay.io/keycloak/keycloak:26.0.7
COPY realm-carga-uy.json /opt/keycloak/data/import/realm-carga-uy.json
CMD ["start", "--import-realm"]
```

```powershell
docker build -t nicohm/carga-keycloak:1.0 keycloak
docker push nicohm/carga-keycloak:1.0
```

El realm usa `${KC_CARGA_APP_SECRET:…}` y `${KC_CARGA_APP_REDIRECT_URI:…}`: Keycloak los reemplaza con las variables del nodo **al importar**. No hace falta tocar el JSON.

## 3. Base de datos

En phpPgAdmin (`https://node6366-carga-uy-tsi.web.elasticloud.uy/`, usuario `webadmin`), en **dos ejecuciones separadas**:

```sql
create role keycloak login password '<contraseña de la base keycloak>';
```

```sql
create database keycloak owner keycloak;
```

Si después hay que cambiar la contraseña: `alter role keycloak password '<nueva>';` y actualizar `KC_DB_PASSWORD`.

## 4. Nodo Keycloak (6432)

Capa **Docker Image** con `nicohm/carga-keycloak:1.0`, 4 cloudlets reservados y 10 de límite, sin IP pública.

Variables (⚙ → Variables):

| Variable | Valor |
|---|---|
| `KC_DB` | `postgres` |
| `KC_DB_URL` | `jdbc:postgresql://node6366-carga-uy-tsi.web.elasticloud.uy:5432/keycloak` |
| `KC_DB_USERNAME` | `keycloak` |
| `KC_DB_PASSWORD` | *secreto* (la del `create role`) |
| `KC_BOOTSTRAP_ADMIN_USERNAME` | `admin-carga` |
| `KC_BOOTSTRAP_ADMIN_PASSWORD` | *secreto* |
| `KC_HOSTNAME` | `https://node6432-carga-uy-tsi.web.elasticloud.uy` |
| `KC_HOSTNAME_BACKCHANNEL_DYNAMIC` | `true` |
| `KC_HTTP_ENABLED` | `true` |
| `KC_PROXY_HEADERS` | `xforwarded` |
| `KC_HEALTH_ENABLED` | `true` |
| `KC_CARGA_APP_SECRET` | *secreto* (el mismo que `OIDC_CLIENT_SECRET` de carga-app) |
| `KC_CARGA_APP_REDIRECT_URI` | `https://carga-uy-tsi.web.elasticloud.uy/carga-uy/api/auth/gubuy/callback` |
| `JELASTIC_EXPOSE` | `8080` |

`KC_CARGA_APP_SECRET` y `KC_CARGA_APP_REDIRECT_URI` solo se aplican en la **primera importación**. Si hay que cambiarlos después: consola → realm `carga-uy` → *Clients → carga-app*.

## 5. Variables de carga-app (6369)

| Variable | Valor |
|---|---|
| `OIDC_ISSUER` | `http://node6432-carga-uy-tsi.web.elasticloud.uy:8080/realms/carga-uy` |
| `OIDC_CLIENT_ID` | `carga-app` |
| `OIDC_CLIENT_SECRET` | *secreto* (el mismo que `KC_CARGA_APP_SECRET`) |
| `OIDC_REDIRECT_URI` | `https://carga-uy-tsi.web.elasticloud.uy/carga-uy/api/auth/gubuy/callback` |

> **Después de cambiar variables, reiniciar el nodo** (⟳ *Reiniciar nodos*). Las variables solo se leen al arrancar, y "Aplicar" no siempre reinicia WildFly. Además, carga-app guarda el discovery en memoria hasta el próximo reinicio. Si se cambian las dos cosas, reiniciar primero Keycloak y después carga-app.

## 6. Verificación

1. Log de Keycloak (nodo 6432 → Log → `run.log`, botón de recargar):
   - `Realm 'carga-uy' imported` (solo el primer arranque);
   - `Keycloak 26.0.7 on JVM … started` y `Profile prod activated`.
2. Discovery: `https://node6432-carga-uy-tsi.web.elasticloud.uy/realms/carga-uy/.well-known/openid-configuration` → `"issuer":"https://node6432-…/realms/carga-uy"`.
3. Log de carga-app: un `WFLYSRV0025 … started` posterior al cambio de variables.
4. `https://carga-uy-tsi.web.elasticloud.uy/carga-uy/` → **Ingresar con Keycloak** → login de Keycloak → vuelve a carga.uy con la sesión iniciada.

### Problemas conocidos

| Síntoma | Causa | Solución |
|---|---|---|
| El discovery no responde | Keycloak no arrancó (le faltan variables o está arrancando) | Revisar `run.log`; el primer arranque tarda ~40 s |
| `password authentication failed for user "keycloak"` | `KC_DB_PASSWORD` no coincide con el rol | `alter role keycloak password '…'` y pegar el mismo valor, sin comillas ni espacios |
| "No se pudo ingresar con Keycloak" + `ConnectException` en el discovery | `OIDC_ISSUER` con la URL pública https, o carga-app sin reiniciar | Usar la URL interna `http://…:8080` y reiniciar carga-app |
| El log del panel muestra un error que ya se arregló | El visor no se actualiza solo | Volver a hacer clic en `run.log` |

## 7. Administrar usuarios

**Consola:** `https://node6432-carga-uy-tsi.web.elasticloud.uy/admin/`. Arriba a la izquierda, elegir el realm **carga-uy** (los usuarios de la app no están en `master`).

### Cómo se reparten las responsabilidades

| Qué | Dónde |
|---|---|
| Que una persona pueda **ingresar** (usuario, contraseña, cédula) | Keycloak |
| Su **rol** (funcionario, autoridad, responsable…) | carga-app → backoffice → administración de usuarios |
| Su **empresa** | carga-app (alta y aprobación de la empresa) |

carga-app identifica a la persona por la **cédula** (claim `numero_documento`):

- si existe un usuario en `app_user` con esa cédula, ingresa como él, con sus roles y su empresa;
- si no existe, lo crea **sin rol**, y después un administrador le asigna el rol;
- si está desactivado en carga-app, el ingreso se rechaza ("Tu cuenta fue desactivada").

### Agregar

*Users → Add user*:

1. **Username**, **Email**, **First name**, **Last name**.
2. **Cédula** (atributo `numero_documento`). Es obligatoria: sin ella, carga-app rechaza el ingreso.
3. Activar **Email verified** (Antel no tiene correo configurado para Keycloak).
4. **Create**.
5. *Credentials → Set password*, con **Temporary** desactivado (o activado, si la persona tiene que cambiarla en su primer ingreso).

### Modificar

*Users →* buscar el usuario:

- **Datos**: pestaña *Details*. Cambiar la cédula equivale a **otra persona** para carga-app.
- **Contraseña**: *Credentials → Reset password*.
- **Bloquear sin borrar**: apagar **Enabled**.

### Eliminar

*Users →* usuario → *Action → Delete*.

Borrar en Keycloak **no** borra el usuario de carga-app (`app_user`, roles, empresa e historial siguen ahí). Para cortar el acceso por completo, desactivarlo también en el backoffice de carga-app.

### Usuarios de prueba del realm

El realm trae `responsable`, `chofer`, `autoridad`, `funcionario`, `ciudadano` y `sincedula`, con una contraseña de prueba que está en el repo. En Antel:

- **Cambiarles la contraseña** (*Credentials → Reset password*) por una que solo conozca el equipo.
- `responsable` y `chofer` existen en la base de carga-app (migración 000002) pero están desactivados (`scripts/disable-demo-users.sql`). Para usarlos **solo por Keycloak**, sin la contraseña local pública:

  ```sql
  update app_user
  set active = true, password_hash = null
  where email in ('responsable@demo.carga.uy', 'chofer@demo.carga.uy');
  ```

  Con `password_hash` nulo, el login con usuario y contraseña de carga-app siempre falla; el ingreso por Keycloak funciona.
- `autoridad`, `funcionario` y `ciudadano` no existen en la base de Antel: carga-app los crea sin rol la primera vez que ingresan.

### Los cambios se conservan

Lo que se hace en la consola queda en la base `keycloak`, no en `realm-carga-uy.json`. Reiniciar el nodo o subir otra versión de la imagen **no lo pisa**, porque el realm solo se importa si todavía no existe. Para que un cambio también llegue a los entornos locales, hay que agregarlo al JSON del repo.

## 8. Pendientes de seguridad

- [ ] **Admin permanente**: `admin-carga` es temporal. En el realm **master** → *Users → Add user* → *Credentials* → *Role mapping* → rol **admin**. Después borrar `admin-carga` y sacar `KC_BOOTSTRAP_ADMIN_PASSWORD` de las variables.
- [ ] Cambiar la contraseña de los usuarios de prueba.
- [ ] Restringir el acceso público a la consola de administración (el ADR de Keycloak lo pide).
