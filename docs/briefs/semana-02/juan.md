# Brief S2 — Juan — Móvil

## Contexto

La sincronización sin conexión (M4 a M6) ya está en `main` y probada contra el backend real. Al probar `main` aparecieron dos errores que impiden usar la app y el endpoint del viaje; los arreglos están hechos y probados en ramas locales. Esta semana se suben primero (destraban a todos), se corrige lo que surja y se completan los casos de conflicto en la app.

## Tareas

### M9 — Arreglos en `main` (S · 1 pt) — ⚠️ día 1
- **Qué:** PR de la rama `fix/semana1-correcciones`, con dos commits:
  - `GET /api/chofer/viaje-asignado` daba 500 por alias en un `join fetch`.
  - La app no compilaba (faltaba declarar `kotlin-kapt` en el build raíz).
- La guía `DEPLOY.md` y `scripts/dev/seed-chofer-demo.sql` (datos de prueba) van en la rama de estos briefs (`docs/briefs-semana-02`).
- **Terminado:** mergeados; desde `main` el backend devuelve el viaje y la app compila.

### M9b — Correcciones (S · 1 pt)
- **Qué:** atender lo que surja en las revisiones de esos PRs y de tu código ya mergeado (M4 a M6).

### M10 — Conflictos en la app (M · 2 pts)
- **Qué:** implementar los casos en que el viaje cambió en el servidor mientras el chofer tenía eventos pendientes:
  - **viaje reasignado o cancelado** (el servidor devuelve otro viaje o 204): conservar los eventos pendientes del viaje anterior hasta enviarlos y avisar al chofer;
  - **viaje modificado** (cambiaron sus datos; no alcanza con `version`, ver M13): actualizar los datos sin perder el estado local mientras haya pendientes;
  - **evento rechazado** (`INVALID_TRANSITION`): ya se muestra; verificar que el estado local quede coherente con el del servidor.
- Sin documento por ahora (la letra lo exige para la entrega final; queda como pendiente).
- **Terminado:** tests del repositorio para cada caso y caso C10 de la guía de pruebas OK.

### M11 — Correlation ID en el backend (S · 1 pt)
- **Qué:** filtro en `carga-web` que toma el `X-Correlation-ID` del request (o genera uno), lo agrega a los logs de ese request y lo devuelve en la respuesta.
- Dejarlo documentado para que Dámaso lo propague a los mensajes y a las llamadas a nodos cuando haga B10 y B11 (semana 3).
- **Terminado:** en los logs de WildFly se ve el mismo ID que mandó la app.

### M13 — Pruebas pendientes de la guía (S · 1 pt)
- **Qué:** correr los casos de `Guia_Pruebas_Mobile_Semana1` que no se llegaron a probar: C10 (conflicto), C11 (sesión vencida) y C12 (cerrar sesión con pendientes). Anotar el resultado; si algo falla, va a M9b.
- **Resultado (23/10, emulador contra el backend en Docker, app con M14 y M10):**

  | Caso | Resultado | Detalle |
  |---|---|---|
  | C10 | ✅ OK | El inicio registrado sin conexión queda rechazado (`INVALID_TRANSITION`), se muestra en "Eventos rechazados por el servidor" y no se reintenta. |
  | C11 | ✅ OK | Con la clave JWT cambiada, la app vuelve al login; después de entrar se envía el incidente pendiente. |
  | C12 | ✅ OK | El evento pendiente no se borra al cerrar sesión y se envía después del login. |

  - **Error encontrado y corregido (en M10):** en el servidor la `version` del viaje es 1 + cantidad de eventos, así que también sube con los eventos del propio chofer. La app mostraba "Tu empresa modificó los datos" después de cada sincronización; ahora el aviso compara origen, destino, rubro, fecha y vehículo.
  - **Pendiente menor:** después de sincronizar, la barra sigue diciendo "Sin conexión (modo local)" hasta tocar Actualizar.

### M14 — Aviso de vencimiento de sesión (S · 1 pt)
- **Qué:** la app lee el vencimiento del token (`exp`) y avisa al chofer cuando le quedan pocas horas, para que vuelva a iniciar sesión antes de salir a la ruta sin conexión.
- **Terminado:** con un token por vencer se ve el aviso; test unitario de la lectura de `exp`.

## Ramas sugeridas
`fix/semana1-correcciones` · `feature/mobile-conflictos` · `feature/correlation-id` · `feature/mobile-aviso-sesion`
