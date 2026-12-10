# N6 — Pantalla de nodos del administrador

Ruta: `backoffice/administradores/nodos.html`. Se incorporó al menú del **ADMINISTRATOR**, con sesión aislada de backoffice. La pantalla permite listar y filtrar por tipo/estado, crear, modificar, activar/desactivar y regenerar credenciales. Muestra la última comunicación como `lastSeenAt`, o «Sin comunicación registrada».

## Semáforo de salud

El semáforo usa `lastSeenAt`, actualizado cuando el nodo se autentica correctamente. Para nodos activos indica verde hasta 5 minutos, amarillo después de 5 y hasta 20 minutos, y rojo después de 20 minutos. Sin fecha, con fecha inválida o futura indica «Desconocida»; los desactivados figuran como «No evaluada». Los umbrales son orientativos: no existe un intervalo de comunicación garantizado para todos los tipos de nodo y la autenticación no confirma que el equipo funcione correctamente. El color se recalcula cada minuto con los datos cargados; el botón «Actualizar» consulta nuevamente el servidor y actualiza también los viajes activos.

## Estado de la dependencia N2

**Contrato de consumo provisional, pendiente de confirmación con la API de Dámaso.** Al preparar esta rama, `main` (`7c426eb`) no contiene `/admin/nodos`, ni la migración de credenciales/`last_seen_at`, ni la ingesta autenticada de CU-14/CU-15. La interfaz funciona en el modo demo previsto por el brief. No se implementó una segunda API de nodos ni se modificó el esquema, que corresponden a N1/N2/N3.

Todas las llamadas quedaron aisladas en `assets/js/nodos-api.js`. Cuando se integre N2, deben cotejarse estas rutas y campos con su contrato definitivo antes de afirmar que funciona con el mock real:

| Operación | Ruta relativa a `/api` | Cuerpo / respuesta esperados |
|---|---|---|
| Listar | `GET /admin/nodos` | Array de nodos. |
| Crear | `POST /admin/nodos` | Recibe configuración; devuelve `{node, credential}` con el secreto una sola vez. |
| Modificar | `PUT /admin/nodos/{id}` | Recibe configuración; devuelve el nodo actualizado. |
| Activar/desactivar | `PUT /admin/nodos/{id}/estado` | Recibe `{active: true|false}`. |
| Regenerar | `POST /admin/nodos/{id}/credencial` | Devuelve `{node, credential}`; la anterior debe quedar revocada en N3. |

Configuración: `{name, nodeType, active, baseUrl, vehicleId}`. Campos de lectura del nodo: `{id, name, nodeType, active, baseUrl, vehicleId, lastSeenAt}`. Los tipos son `TRACKING` y `SCALE`. `baseUrl` se exige para balanzas; admite HTTP para Docker local y HTTPS para la nube. `vehicleId` es opcional hasta la decisión de GPS por vehículo o plataforma de flota. En JSON se usan `baseUrl`, `lastSeenAt` y `vehicleId`; en la base, los correspondientes nombres snake_case.

Las llamadas usan `Authorization: Bearer <JWT>` del backoffice y `requiredRole: ADMINISTRATOR`. Los errores de la API se muestran sin cambiar automáticamente a datos demo. La autorización efectiva y la auditoría de modificaciones deberán ser verificadas en el EJB de N2.

## Credencial de un solo uso

La respuesta de creación/regeneración muestra `credential` en un diálogo con botón **Copiar credencial** y un aviso de que no volverá a verse. Se borra del DOM al cerrar, cancelar con Escape, cambiar de página o dejar oculta la pestaña. Si la respuesta llega con la página oculta, el secreto se descarta y se indica que deberá regenerarse. No se agrega a listados, URL, logs ni almacenamiento de sesión. Al listar se conservan solo los campos de visualización, descartando propiedades inesperadas.

La rotación tiene una confirmación propia de la pantalla que explica que la anterior dejará de servir y habrá que reconfigurar el nodo. Los fallos conservan la operación para poder reintentar. Si el navegador no permite copiar al portapapeles, se selecciona el texto para la copia manual.

## Modo demo y prueba pendiente de punta a punta

Entrar desde `backoffice/index.html` con el modo de prueba de administrador; abrir **Nodos**. La extensión `semana05-demo.js`, cargada solo en las pantallas nuevas, permite crear/modificar/activar/desactivar y regenerar. Devuelve una credencial aleatoria con el formato `<id>.<secreto>` y nunca la persiste. Las credenciales demo **no autentican al mock real**: no existe todavía el servidor N2/N3 que guarde su hash y la valide.

Las pruebas en `tests/web/semana05.test.cjs` ejecutan los scripts entregados y cubren la sesión correcta, creación, edición, activación, copia, borrado del secreto, rotación, reintentos, errores y ausencia de cambio automático a demo.

Cuando estén N2 y N3, falta ejecutar esta aceptación sobre su implementación:

1. Crear un nodo TRACKING con un administrador real.
2. Copiar la credencial que se devuelve una sola vez y configurarla en el mock con `TRACKING_NODE_CREDENTIAL`.
3. Enviar una posición y verificar la actualización de `lastSeenAt`.
4. Desactivar el nodo y comprobar `401` en la ingesta.
5. Reactivar y regenerar; comprobar que la clave anterior deja de funcionar y la nueva sí funciona.
6. Reabrir el listado y comprobar que el secreto no se puede recuperar.

Esta prueba de autenticación real queda identificada como dependencia externa, no como una prueba aprobada de esta rama.
