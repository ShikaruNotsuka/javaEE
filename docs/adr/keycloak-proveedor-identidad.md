# ADR 04: Keycloak como proveedor de identidad para CU-01 (reemplaza a gub.uy)

## Estado
* **Aceptado** (2026-11-18)

## Contexto
CU-01 pide que el ciudadano entre con una identidad externa y que el sistema lo reconozca por su cédula. Hasta la semana 5 se usaba el entorno de testing de **ID Uruguay (gub.uy)**:
- las URL de autorización, token y userinfo estaban fijas en `GubUyAuthService`;
- las credenciales del cliente dependían de un alta en ID Uruguay que el equipo no controla;
- solo servía con las URI de redirección registradas allá, así que no se podía probar en cada máquina ni en Antel sin pedir un cambio.

En el monitoreo del 16/11 se decidió **reemplazar gub.uy por Keycloak**.

## Decisión
- Se usa **Keycloak 26** con un realm propio, `carga-uy`, versionado en `keycloak/realm-carga-uy.json`.
  - El cliente confidencial `carga-app` usa el flujo de código con `client_secret`.
  - Un mapper del cliente publica el atributo `numero_documento` del usuario en el userinfo y en el ID token, con el mismo nombre de claim que usa ID Uruguay.
  - Trae usuarios de prueba con la misma cédula que los del seed (`responsable`, `chofer`, `autoridad`, `funcionario`), uno nuevo (`ciudadano`) y uno sin cédula (`sincedula`). La contraseña de todos es `Demo1234`.
- **`GubUyAuthService` ya no tiene URL fijas.** Lee el *discovery* (`<OIDC_ISSUER>/.well-known/openid-configuration`) la primera vez y lo guarda en caché.
  - Si el discovery falla, no queda en caché, así que se reintenta en el próximo ingreso.
  - La configuración va en `OIDC_ISSUER`, `OIDC_CLIENT_ID`, `OIDC_CLIENT_SECRET`, `OIDC_REDIRECT_URI` y, opcionalmente, `OIDC_SCOPE`.
  - Las `GUBUY_*` se aceptan como respaldo.
- **El resto del flujo no cambia:**
  - el `state` de un solo uso en el servidor y en la cookie;
  - el código de canje para que el JWT no quede en la URL;
  - el alta por cédula sin roles;
  - las rutas `/api/auth/gubuy/*`, así no cambian la URI de redirección ni la app móvil.
- **En `docker compose`**, el servicio `carga-keycloak` corre en modo desarrollo (`start-dev --import-realm`) en el puerto **8090**, porque el 8081 lo usan los mocks.
  - `KC_HOSTNAME` es la URL del navegador.
  - Con `KC_HOSTNAME_BACKCHANNEL_DYNAMIC=true`, el token y el userinfo responden también en `http://carga-keycloak:8080`, que es la URL que usa `carga-app` dentro de la red de Docker.

## Consecuencias
- CU-01 se puede probar en cualquier máquina con `docker compose up`, sin credenciales externas.
- Volver a ID Uruguay (u otro proveedor OIDC) es solo de configuración:
  - `OIDC_ISSUER=https://auth-testing.iduruguay.gub.uy/oidc/v1`;
  - `OIDC_SCOPE=openid personal_info email document`;
  - las credenciales de ese cliente.
- En Antel (KC-AN), Keycloak tiene que correr en modo producción:
  - `start`, con HTTPS y una base persistente;
  - la consola de administración sin acceso público;
  - la URI de redirección del cliente apuntando a `carga-app` en Antel.
- El realm se vuelve a importar en cada arranque del contenedor de desarrollo: los cambios hechos a mano en la consola se pierden si no se pasan al JSON.

## Alternativas descartadas
- **Seguir con ID Uruguay testing:** depende de un alta externa y de URI registradas, y no se puede levantar en cada máquina.
- **Un emulador propio de gub.uy (#76):** había que mantener un servidor OIDC hecho a mano. Keycloak es un proveedor real, con consola, usuarios y discovery estándar.
