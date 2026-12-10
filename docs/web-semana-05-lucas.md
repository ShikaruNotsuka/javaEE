# Web — Lucas, semana 05

Se trabajó en `feature/web-semana-05-lucas` desde `main` actualizado con `origin/main` en `7c426eb`, siguiendo el [brief de Lucas](briefs/semana-05/lucas.md) y el [plan semanal](briefs/semana-05/_plan.md).

## Alcance y estado

| Tarea | Resultado |
|---|---|
| Pendiente de ramas antiguas | Se verificó que `feature/web-gestion-viajes-empresas-auditoria` y `feature/web-frontoffice-lucas` ya no existían en local ni en `origin`. Se conservó la rama de respaldo. |
| CU-22a, API | Se implementaron listado paginado y detalle de viajes de todas las empresas. Se validó OFFICIAL en filtro y EJB, con filtros y orden en PostgreSQL. |
| CU-22b, pantalla | Se agregaron filtros, paginación, guía, línea de tiempo de eventos/pesajes, última posición y casos con estado. Se agregó la entrada al menú del funcionario. |
| Enlace a CU-23b | Se preparó el enlace a `infracciones.html` con los identificadores del caso/viaje/vehículo. Se muestra solo si la página existe; todavía falta la bandeja de Nicolás C en `main`. Los casos se muestran en el propio monitoreo. |
| N6, pantalla de nodos | Se implementaron listado, filtros, alta, edición, activación/desactivación, última comunicación y rotación. Se mostró la credencial una sola vez y se probó copia/borrado. |
| N6, integración real | **Pendiente de N1/N2/N3**. Se implementó el modo demo autorizado por el brief y se aisló el contrato de consumo provisional. No se afirmó autenticación de un mock real con una credencial demo. |
| Extras | No se incorporaron CU-22c (sin señal) ni mapa. No forman parte del alcance obligatorio y falta la migración/decisión de nodos necesaria para usar `last_seen_at`. |

## Contratos y puntos de integración

- [API de monitoreo](api/monitoreo.md): filtros, paginación, campos, fechas ISO con offset, estados derivados de eventos y consultas constantes.
- [Pantalla de nodos](api/nodos-backoffice.md): rutas/campos propuestos de consumo de N2, manejo del secreto, demo y aceptación pendiente con CU-14/CU-15.
- `api.js` conservó las entradas existentes y agregó únicamente `funcionario-monitoreo` y `admin-nodos`. No se implementaron las pantallas de Nicolás C o Mateo ni se agregaron enlaces de menú a rutas inexistentes.
- `nodos-api.js` concentra las llamadas que deben ajustarse si el contrato final de Dámaso difiere. `monitoreo.js` concentra la ruta de la bandeja de casos en `inbox`.

Se utilizaron las tablas ya presentes y DTOs escalares: dos consultas para el listado, cinco para el detalle, sin consultas por cada viaje de la lista. Se mantuvieron las migraciones existentes intactas y no se agregó ninguna nueva. Tampoco se cambió configuración de Antel, autenticación gub.uy, ingesta ni reglas del motor de fiscalización, que pertenecen a otras tareas del plan.

## Verificación del 12/11/2026

| Límite verificado | Evidencia |
|---|---|
| Compilación y pruebas Java | `mvnw.cmd clean verify`: **183 pruebas aprobadas**, sin fallos ni errores, EAR empaquetado. |
| Interacciones y regresión web | `node --test tests/web/*.test.cjs`: **46 aprobadas, 1 omitida**. La omitida fue la integración previa de viajes que requiere su propia configuración. |
| API → PostgreSQL → JSON real | `scripts/test-monitoring-api.ps1`: **7 pruebas aprobadas**, con PostgreSQL 16 y WildFly 41 en una base descartable aislada. |
| Contenido de la API | Se verificaron empresas activas/inactivas, orden, paginación, fechas locales inclusivas, estados derivados de eventos, detalle completo, registros sin viaje excluidos, fechas ISO y 400/401/403/404. |
| Pantalla de nodos | Los scripts entregados pasaron pruebas de crear/editar/activar, copiar/ocultar, rotar/reintentar y no persistir secretos. Se probó también la respuesta sin API, sin cambiar automáticamente a demo. |
| Revisión visual | No se pudo realizar: la herramienta no dispuso de apps ni navegadores conectados. Las pruebas de interacción usaron un DOM mínimo y no equivalen a una revisión de diseño en un navegador real. |
| Antel | No se desplegó. Quedó pendiente la validación de punta a punta con la nube y las tareas N2/N3 de otros responsables. |

Durante la integración se detectó que la configuración JSON de WildFly enviaba `OffsetDateTime` como números. Se corrigió el DTO para entregar explícitamente fechas ISO 8601 con offset, y se verificó ese formato mediante HTTP.

El entorno Docker reproducible publica únicamente `127.0.0.1:18080`, usa una base en memoria con nombre propio y no modifica datos ni servicios de desarrollo. Las instrucciones y el usuario de prueba figuran en el contrato de monitoreo.

## Commit, PR e integración

La creación del commit y la apertura del PR quedaron sujetas a la autorización pedida por el usuario. Se propone un PR en borrador mientras falten la validación de N6 con la API real y la conexión de la bandeja de casos. Antes de mergear se requiere una revisión aprobada y luego verificar `main` en Docker y en Antel cuando esté disponible, conforme al plan.
