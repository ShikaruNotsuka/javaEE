# Brief S5 — Juan — Nube de Antel, gub.uy seguro y entrega

## Contexto

Esta semana terminás de configurar la **nube de Antel** con Nicolás H:
- él levanta la base y los mocks (AN1);
- vos, `carga-app` y la prueba de punta a punta contra la nube, con la app y la web.

La demo del lunes se hace en Antel. La guía de despliegue ya está en `docs/DEPLOY-NUBE.md` (#67); lo marcado con ⏳ se completa al ver el panel.

Además:
- arreglás la seguridad de **CU-01 (gub.uy)**, que entró directo a `main`;
- dejás en verde el **pipeline del GitLab de FING** para la entrega;
- revisás PRs para que ninguno quede sin aprobación.

## Pendiente de semanas anteriores (primero)

- **A1 — Imagen de `carga-app`:** publicarla, para que la guía tenga el nombre real (hoy dice ⏳), y confirmar que no lleva valores de desarrollo adentro.
- **Documento de arquitectura:** cargar CU-11, CU-12 y CU-20 como quedaron implementados.

## Tareas

### AN3 — `carga-app` en Antel (M · 2 pts, ⚠️ viernes)
- Desplegar `carga-app` sobre la base y los mocks de Nicolás H (AN1), con las variables de la sección 5 de la guía:
  - `DB_*`, `JWT_SECRET` y `BALANZAS_URL`;
  - `BOOTSTRAP_ADMIN_*` solo para el primer arranque; después se vacía.
- Publicar solo el 8080, por HTTPS. El 9990, nunca.
- Si Elastic Cloud no corre el contenedor directamente, desplegar el EAR en un WildFly del panel (plan de respaldo).
- En la guía:
  - dejar escrito cómo se redespliega `main`;
  - completar los ⏳ que te tocan.
- Secretos nuevos, y solo en el panel.
- **Terminado:** `https://<antel>/carga-uy/api/health` responde `UP`, con la base `UP`, y el administrador del bootstrap entra al backoffice.

### AN4 — Punta a punta en la nube (S · 1 pt, domingo)
- La app apunta a la URL HTTPS de Antel (`carga.apiBaseUrl` o un *build type* de la nube).
- La web la sirve el mismo WildFly: revisar que las rutas relativas funcionen con el dominio de Antel.
- Con `main` redesplegado:
  - correr la demo del plan de punta a punta;
  - dejar la guía en PDF, con los usuarios y los pasos.
- **Terminado:**
  - el chofer entra desde el emulador contra Antel y ve su viaje;
  - la demo queda probada en la nube el domingo;
  - cada problema que aparezca queda avisado a su responsable.

### G1 — CU-01: gub.uy seguro (M · 2 pts, viernes)
- En `AuthResource` y `GubUyAuthService`:
  - validar el `state` del callback contra el que se generó (cookie o sesión, con vencimiento);
  - no mandar el JWT en la URL (`?token=`), sino un código de un solo uso que la web o la app canjean por el token;
  - no devolver el mensaje de la excepción al cliente.
- Un usuario nuevo que entra por gub.uy queda **sin roles**, igual que con el signup.
- **Terminado:**
  - un callback con `state` inválido da error;
  - el token no aparece en la URL ni en el historial;
  - hay tests de los tres casos;
  - entra por PR, con revisión.

### E1 — Pipeline en el GitLab de FING (M · 2 pts, sábado)
- Repo espejo en el GitLab de FING, con un `.gitlab-ci.yml` que tenga:
  - compilación (`mvn package`);
  - tests;
  - análisis estático (por ejemplo, SpotBugs o Checkstyle).
- Sin secretos en el pipeline.
- **Terminado:** el pipeline de `main` está en verde en GitLab.

## Ramas sugeridas
`chore/deploy-antel` · `fix/gubuy-seguridad` · `chore/gitlab-ci`
