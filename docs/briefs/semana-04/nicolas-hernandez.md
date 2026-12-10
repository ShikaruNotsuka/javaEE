# Brief S4 — Nicolás Hernández — Base y mocks en Antel + decisión de nodos

## Contexto

Esta semana el sistema pasa a la **nube de Antel**, con Juan. Vos te encargás de la **base PostgreSQL de Antel** (sin Supabase) y de llevar los **mocks también a Antel**, como un servicio aparte del central. Además llevás a la reunión del sábado la decisión sobre la **gestión y autenticación de los nodos** (CU-13 y CU-14).

Tareas **prioritarias para el sábado**; como máximo, el domingo a la noche.

> ⏸️ **Nube de Antel en pausa.** El código proporcionado por el profesor no funciona, así que el despliegue en Antel (tus A2 y A4) queda en pausa hasta que se resuelva. La demo del lunes se hace en **Docker local**. Mientras tanto: sacá Supabase del repo (abajo), llevá la decisión R2 y, si da el tiempo, B8.

## Pendiente de semanas anteriores

- **B8 — Tests del filtro de autenticación:** no hay un test propio de `AuthenticationFilter` (rutas públicas, token vencido, cuenta desactivada, rol que no corresponde).

## Tareas

### Sacar Supabase del repo (sábado)
- Sacar las variables `SUPABASE_*` de `.env.example` y las menciones a Supabase de `README.md` y `DEPLOY.md`. No depende de Antel.

### A2 — PostgreSQL en Antel (⏸️ en pausa)
- Crear la base en Antel, con un usuario propio y acceso solo desde `carga-app`.
- Correr las migraciones en orden (`supabase/migrations/*.sql`, que son SQL estándar). Sin datos demo.
- Primer administrador con las variables `BOOTSTRAP_ADMIN_*` (`AdminBootstrapBean`).
- **Terminado:** Juan puede desplegar `carga-app` contra esta base (A3) y el administrador entra.

### A4 — Mocks en Antel (⏸️ en pausa)
- Desplegar `carga-mocks` (balanza, tracking y PDI) en Antel, como un contenedor o servicio **separado** de `carga-app`, para poder simular su caída sin afectar al central.
- `carga-app` en Antel apunta a esa URL por variable de entorno.
- **Terminado:** desde Antel, `GET /balanzas/pesajes` del mock responde, y la caída simulada (`/control/toggle-outage`) se ve en el central.

### R2 — Decisión: CU-13 y CU-14, nodos periféricos (sábado, en la reunión)
- Hoy el simulador de tracking manda posiciones con un token de **administrador** pegado a mano, que vence a las 12 horas. Eso no puede quedar así.
- Llevar una propuesta para:
  - **CU-14:** cómo se autentica un nodo (por ejemplo, credencial o API key por nodo guardada en `peripheral_node`, o un token de servicio con un rol `NODE`);
  - **CU-13:** qué gestiona el administrador desde el backoffice (alta, baja y activar o desactivar nodos, y regenerar su credencial).
- **Terminado:** decisión escrita, con las tareas para la semana 5 (CU-15 depende de esto).

## Ramas sugeridas
`chore/postgres-antel` · `chore/mocks-cloud` · `docs/decision-nodos`
