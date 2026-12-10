# Web — Lucas, semana 04

Se implementaron CU-24 y CU-25 en `feature/frontoffice-publico`, partiendo de `main` actualizado con `origin/main` en `d458f26`. Se siguieron el [brief de Lucas](briefs/semana-04/lucas.md) y el [plan semanal](briefs/semana-04/_plan.md).

## Entrega

| Requisito | Implementación |
|---|---|
| CU-25 público por RUT | `PublicInformationResource` y `PublicInformationBean`, con dos campos de salida: `enabled` y `permitsStatus`. |
| Empresa habilitada, permiso vencido y RUT inexistente | `permisos.html` distinguió habilitación, vigencia, inicio futuro y ausencia de permisos; los errores 400/404 mostraron mensajes claros. |
| CU-24 con datos reales y grupos pequeños ocultos | `publico.html` consultó cifras nacionales de empresas/vehículos y viajes por mes cerrado. El servidor suprimió grupos por debajo de cinco empresas; en viajes también exigió cinco vehículos y cinco choferes. |
| Acceso desde el inicio sin login | Se agregaron enlaces a ambas pantallas en `index.html`. Las consultas públicas no utilizaron sesiones ni datos demo. |
| Contrato, umbral y protección de datos | Se documentaron en [api/publico.md](api/publico.md). Se usaron proyecciones escalares y DTO específicos, sin publicar entidades ni identificadores. |
| Reglas de la semana | Se mantuvieron nombres de código/JSON en inglés. No se modificaron migraciones ni se agregaron secretos. Se verificó en Docker local, con Antel en pausa. |

El estado de permisos resumió los permisos de vehículos existentes en el modelo. Se informó por separado de la habilitación de empresa, sin inventar un permiso empresarial nuevo ni condicionar el trabajo a cambios de esquema de otros compañeros.

## Verificación del 6/11/2026

| Límite verificado | Evidencia |
|---|---|
| Compilación y reglas Java | `mvnw.cmd clean verify`: **126 pruebas, 0 fallos, 0 errores**, EAR empaquetado. |
| Interacción de las pantallas y regresión web | `node --test tests/web/*.test.cjs`: **36 aprobadas y 1 omitida**. La omitida fue una integración previa de viajes que requiere configuración propia. Se verificaron errores, carga, consultas obsoletas, ausencia de sesión y resolución del contexto de la aplicación. |
| API → PostgreSQL → JSON real | `scripts/test-public-api.ps1`: **7 pruebas de integración aprobadas**, con PostgreSQL 16 y WildFly 41 en contenedores. Se comprobaron acceso anónimo, listas exactas de campos, umbrales de cuatro/cinco, chofer único, límites temporales de Uruguay, duplicados, ITV y permisos. |
| Entrega de páginas | Ambas páginas y sus enlaces desde el inicio respondieron HTTP 200 sin login en Docker. |
| Revisión visual | Quedó pendiente: la herramienta de navegador no tuvo ninguna sesión disponible y rechazó abrir el navegador integrado. No se afirmó validación visual ni de diseño móvil. |

El entorno de integración usó una base descartable aislada de la base de desarrollo. Las instrucciones para reproducirlo y sus RUT de prueba quedaron en el contrato público.

## Ramas antiguas

Se comprobó con `git merge-base --is-ancestor` que los siguientes extremos eran ancestros de `origin/main`; no tenían commits sin integrar:

- `feature/web-gestion-viajes-empresas-auditoria`: `25516ba`.
- `feature/web-frontoffice-lucas`: `3662d52`.

Se eliminaron ambas ramas remotas y la referencia local de `feature/web-frontoffice-lucas`. Se conservó la rama de respaldo existente.

## Revisión e integración

El commit y la apertura del PR quedaron sujetos a la autorización solicitada por el usuario. El PR debe recibir una revisión aprobada antes del merge y luego se debe verificar nuevamente `main` en Docker, conforme al plan semanal.
