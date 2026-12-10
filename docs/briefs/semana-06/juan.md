# Brief S6 — Juan — CU-01 con Keycloak, Antel y coordinación

## Estado al miércoles 18/11

- **Hecho:** el #86 y el #87 están mergeados, junto con el #89 y el #91 (arreglo del mock de balanzas y los roles de `ScaleRestResource`).
- **En curso:** AN3, en `chore/deploy-antel`, todavía sin subir.
- **Pendiente:** KC1 (jueves) y KC-AN (viernes).
- **A seguir:** que Lucas vuelva a presentar el descargo y que Nicolás H resuelva el conflicto del #92.

## Contexto

Es la última semana: la entrega es el **lunes 23/11**. Esta semana tenés:
- **CU-01 con Keycloak:** gub.uy se reemplaza por Keycloak, como pidió el profesor. Lo armás en el compose y después lo levantás en Antel, así no hay pase de manos.
- **La nube de Antel:** la terminás con Nicolás H. Él levanta la base y los mocks el martes (AN1); vos levantás `carga-app` arriba el miércoles y Keycloak el viernes.
- **La coordinación:** seguir al equipo y mergear los PR, probando `main` después de cada uno.

No se hacen esta semana:
- el pipeline de GitLab, porque el profesor no lo pidió;
- el documento de arquitectura, que se actualiza más adelante;
- la demo de punta a punta en Antel.

## Pendiente de semanas anteriores (primero)

- **Mergear el #86 (tracking) y el #87 (cédula de gub.uy):**
  - el #86 cuando lo mire Dámaso;
  - el #87 cuando lo apruebe Nicolás H.
- **Subir la rama `chore/deploy-antel`** con la imagen de `carga-app` (AN3 de la semana 5) y abrir el PR.

## Tareas

### AN3 — `carga-app` en Antel (M · 2 pts, ⚠️ miércoles)
- Desplegar sobre la base y los mocks de AN1, con las variables de la sección 5 de `docs/DEPLOY-NUBE.md`:
  - `DB_*`, `JWT_SECRET`, `BALANZAS_URL`;
  - más adelante, `OIDC_ISSUER`, `OIDC_CLIENT_ID` y `OIDC_CLIENT_SECRET` de Keycloak (KC-AN, tuyo) y `SCALE_CLIENT_KEY` (N9).
- `BOOTSTRAP_ADMIN_*` solo para el primer arranque; después se vacía.
- Publicar solo el 8080, por HTTPS.
- **Terminado:**
  - `/carga-uy/api/health` responde `UP`;
  - el administrador entra al backoffice en Antel;
  - la guía dice cómo redesplegar `main`.

### KC1 — CU-01 con Keycloak (L · 3 pts, jueves)
- **Compose:** servicio `carga-keycloak` (Keycloak 26, `start-dev --import-realm`, puerto **8081**, porque el 8080 es de `carga-app`).
- **Realm `carga-uy`**, versionado en `keycloak/realm-carga-uy.json`, con:
  - el cliente confidencial de `carga-app`, con la URI `/carga-uy/api/auth/gubuy/callback`;
  - usuarios de prueba con el atributo `numero_documento`, iguales a los ciudadanos del seed;
  - un *mapper* de atributo que pone `numero_documento` en el userinfo.
- **Código:**
  - `GubUyAuthService` deja de tener las URL de ID Uruguay fijas;
  - las toma del *discovery* del *issuer* (`OIDC_ISSUER`), con `OIDC_CLIENT_ID` y `OIDC_CLIENT_SECRET`;
  - en el compose y en `.env.example` sin valores reales;
  - se mantiene la lectura de la cédula del #87 (`numero_documento`).
- **Front:** el botón dice "Ingresar con Keycloak".
- **Terminado:**
  - con `docker compose up`, un ciudadano de prueba entra por Keycloak y queda logueado con su cédula;
  - un usuario sin cédula recibe el error claro que ya existe;
  - hay tests de la configuración y del claim;

### KC-AN — Keycloak en Antel (S · 1 pt, viernes, después de KC1)
- Un contenedor de Keycloak con el realm `carga-uy` de KC1, en modo producción (`start`, con su propia base o la de PostgreSQL en un esquema aparte).
- La consola de administración sin acceso público; el login sí, por HTTPS.
- La URI de redirección del cliente apunta a `carga-app` en Antel.
- `OIDC_ISSUER`, `OIDC_CLIENT_ID` y `OIDC_CLIENT_SECRET` van como secretos del panel.
- **Terminado:** un ciudadano de prueba entra con Keycloak en Antel.

## Además
- Escribir el ADR de Keycloak como proveedor de identidad, y por qué reemplaza a gub.uy.

## Ramas sugeridas
`chore/deploy-antel` · `feature/cu01-keycloak` · `chore/antel-keycloak`
