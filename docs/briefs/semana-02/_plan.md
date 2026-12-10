# Semana 2 (20 – 26 oct) — Login con gub.uy y flujo de la empresa

## Cómo terminó la semana 1

- ✅ Cadena del **chofer** de punta a punta: token (B1), API del chofer (B4, B5), app (M1 a M6).
- ⚠️ Cadena de la **empresa** incompleta: faltan las APIs de vehículos y viajes (B2, B3); el front (W2 a W4) y la nueva guía (W1) están en ramas sin mergear.
- ⚠️ Entidades duplicadas entre la rama de Mateo y `main`; decisión de mensajería pendiente (JMS o RabbitMQ).
- 🐞 Dos bugs en `main` ya arreglados en la rama `fix/semana1-correcciones` (Juan): `GET /chofer/viaje-asignado` da 500 y la app no compila.
- 🔑 Ya tenemos **credenciales de prueba de ID Uruguay (gub.uy)**.

## Objetivos

1. **Login con Usuario gub.uy (CU-01)** en la web y en la app, como exige la letra para los ciudadanos.
2. **Cerrar el flujo de la empresa:** el responsable crea y asigna un viaje desde la web → el chofer lo ve en la app → registra eventos → el responsable ve el estado actualizado.
3. **Modelo de datos de la fiscalización** listo para la semana 3.

## Asignación

| Persona | Rol | Tareas | Puntos |
|---|---|---|---|
| Nicolás Hernández | Back | G1 login gub.uy en el backend · G2 retorno en la raíz y configuración · I1 secretos fuera del compose · B8 test del filtro | 7 |
| Dámaso | Back | B2 API vehículos · B3 guías y asignación · B7 eventos de un viaje · B9 decisión de mensajería | 7 |
| Mateo | Web + BD | D1' entidades unificadas · D2' datos demo · D3 modelo de fiscalización y auditoría | 7 |
| Lucas | Web + BD | W6 actualizar rama y PR · W7 conectar vehículos y viajes · W1 nueva guía · G3 "Ingresar con gub.uy" en la web | 7 |
| Nicolás Correa | Móvil | M7 Gradle/JDK actuales · G4 login con gub.uy en la app · M8a foto del incidente (en el dispositivo) | 7 |
| Juan | Móvil | M9 PR de arreglos · M9b correcciones · M10 conflictos en la app · M11 correlation ID · M13 pruebas pendientes · M14 aviso de vencimiento | 7 |

## Cómo funciona el login con gub.uy

```text
Web / App ──► GET /carga-uy/api/auth/gubuy/login      (backend arma la URL con state y nonce)
          ──► gub.uy (auth-testing.iduruguay.gub.uy)  el ciudadano se loguea
          ──► http://localhost:8080/?code=...&state=... (retorno registrado: SOLO la raíz)
          ──► página en la raíz de WildFly reenvía a /carga-uy/api/auth/gubuy/callback
Backend:  canjea el code con el client_secret, valida el id_token (firma, issuer, audience, nonce),
          busca o crea el app_user por cédula y correo (CU-01) y emite NUESTRO token (B1)
          ──► web: vuelve al frontoffice con el token · app: deep link cargauy://login?...
```

### Datos de la integración

- **Ambiente de pruebas:** `https://auth-testing.iduruguay.gub.uy/oidc/v1/.well-known/openid-configuration`
- **Scopes:** `openid document email` (cédula en `numero_documento`, correo en `email`).
- **Retornos registrados:** `http://localhost`, `http://localhost:8080` (y `https://openidconnect.net/callback` para pruebas manuales). Deben coincidir **exactamente**: el backend atiende el retorno en la raíz.
- **Puerto 8080 obligatorio** para probar gub.uy (`APP_HTTP_PORT=8080`). Si otro servicio usa el 8080, apagarlo mientras se prueba.
- **Emulador Android:** `adb reverse tcp:8080 tcp:8080` para que el `localhost` del emulador llegue a la PC.
- **Credenciales:** `GUBUY_CLIENT_ID` y `GUBUY_CLIENT_SECRET` en el `.env` de cada uno. **Nunca en el repositorio**; se comparten por un canal privado. El `client_secret` nunca va en la app ni en el frontend.
- **Login interno:** se mantiene (CU-17: funcionarios, autoridades y administradores, y para la demo).

## Dependencias

```mermaid
flowchart LR
  classDef first stroke-width:3px

  M9["M9 Arreglos en main<br/>(Juan) ★ día 1"]:::first
  G0["Contrato docs/auth-gubuy.md<br/>(Nicolás H) ★ día 1"]:::first
  C1["Contrato docs/api/empresa.md<br/>(Dámaso) ★ día 1"]:::first
  D1["D1' Entidades unificadas<br/>(Mateo) ★ día 1-2"]:::first

  G1["G1 Login gub.uy backend<br/>(Nicolás H)"]
  G2["G2 Retorno en la raíz<br/>(Nicolás H)"]
  G3["G3 gub.uy en la web<br/>(Lucas)"]
  G4["G4 gub.uy en la app<br/>(Nicolás C)"]
  B2["B2 API vehículos<br/>(Dámaso)"]
  B3["B3 Guías y asignación<br/>(Dámaso)"]
  B7["B7 Eventos de un viaje<br/>(Dámaso)"]
  W6["W6 Rama al día + PR<br/>(Lucas)"]
  W7["W7 Conectar vehículos y viajes<br/>(Lucas)"]
  W1["W1 Nueva guía<br/>(Lucas)"]

  G0 --> G1 & G3 & G4
  G1 --> G2
  G2 --> G3 & G4
  C1 --> B2 & B3
  D1 -.-> B3
  B2 --> W7
  B3 --> W7 & W1
  B3 --> B7
  W6 --> W7 & W1 & G3
```

`──►` bloquea · `- - ►` conviene en ese orden pero no bloquea · ★ hacer primero

### Reglas para no pisarse

- **Contratos el día 1:** `docs/auth-gubuy.md` (Nicolás H) y `docs/api/empresa.md` (Dámaso). Web y app trabajan contra el contrato sin esperar la implementación.
- **D1' (Mateo) es aditivo:** agrega entidades y campos, no renombra ni borra lo que ya está en `main`. Es el primer PR de la semana. Si no entró para el miércoles, Dámaso agrega a las entidades de `main` solo lo que necesite para B3.
- **B9 (Dámaso):** si cambia el `Dockerfile`, `docker-compose.yml` o `wildfly/`, va en un PR chico. Nicolás H también toca el compose (I1, variables de gub.uy): el segundo en mergear actualiza su rama.
- **Archivos propios:** entidades de fiscalización (Mateo) y de empresa (Dámaso) en archivos distintos; el login de gub.uy en clases nuevas, sin cambiar el contrato de `docs/auth.md`.

## Demo de cierre (domingo 26)

1. Web: **Ingresar con gub.uy** (usuario de prueba de ID Uruguay) → se crea el perfil con cédula y correo.
2. Web: login del responsable → alta de vehículo → nueva guía asignada al chofer demo.
3. App: el chofer **ingresa con gub.uy** → ve ese viaje → registra eventos con y sin conexión (incidente con foto guardada en el dispositivo).
4. Web: el listado de viajes muestra el estado actualizado.

## Pasa a la semana 3

- **Tracking de punta a punta (B10)** y **balanzas con modo degradado (B11)** — Dámaso.
- **Subida de la foto al servidor (M12)** — completa la foto de M8a.
- Integración con la PDI por SOAP · prueba de performance · health checks y métricas · frontoffice público · juego de datos de prueba · reglas de fiscalización (CU-08 a 10).

> Al correr B10 y B11, la fiscalización de la semana 3 arranca más tarde (necesita pesajes y posiciones). Conviene que B10 y B11 sean lo primero de la semana 3.

## Pendientes a no olvidar

- **Vincular gub.uy con roles:** el primer ingreso crea el perfil sin roles; el rol de responsable o chofer lo asigna un flujo aparte (documento de roles del grupo). Para la demo, asignarlo con el script de datos.
- **Política de conflictos documentada:** la letra exige definirla y documentarla para la entrega final (esta semana solo se implementa, M10).
- **GitLab de FING:** el código y el pipeline deben estar ahí para la entrega final.
- **Credenciales de Elastic Cloud de Antel:** consultar en el monitoreo.
- **Decisión CU-03 / CU-04** (guía y asignación en uno o dos pasos): esta semana B3 los hace en un paso; revisar en el documento de arquitectura.
