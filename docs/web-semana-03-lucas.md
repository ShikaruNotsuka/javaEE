# Web — Lucas, semana 3 (Integrado con `main`)

Documentación de la integración de `feature/web-semana-03-lucas` (PR #51) con `main` (PRs #47, #49 y #50).

## Alcance integrado

| Componente | Archivos | Estado en `main` |
| --- | --- | --- |
| **Detalle del viaje y eventos (`B7`)** | `detalle-viaje.html`, `assets/js/detalle-viaje.js`, `assets/js/ui.js`, `assets/js/viajes.js` | Integrado con `GET /api/empresa/viajes` y `GET /api/empresa/viajes/{id}/eventos` (alias de `/events`). |
| **Tests unitarios de eventos de viaje (`B7`)** | `carga-web/src/test/java/uy/cargauy/ejb/TripEventsTest.java` | Adaptados al modelo de roles centralizado (`app_user_role` + `company_membership`) de PR #49. |
| **Solicitudes y empresas (`W9` / `W10`)** | `frontoffice/ciudadanos/mi-empresa.html`, `frontoffice/funcionarios/index.html`, `assets/js/mi-empresa.js`, `assets/js/funcionarios.js` | Conectados a los endpoints reales de `CompanyApplicationResource` (`/api/company-applications`). |
| **Backoffice y Auditoría (`W8` / `W12` / `W13`)** | `backoffice/index.html`, `backoffice/administradores/index.html`, `backoffice/administradores/auditoria.html`, `assets/js/backoffice-*.js` | Conectados a `/api/admin/usuarios` y `/api/admin/auditoria` con sesión aislada `backoffice`. |

## Integración B7 (Detalle del viaje)

La vista `detalle-viaje.html?id={id}` consume:

| Método | Ruta relativa a `/carga-uy/api` | Respuesta |
| --- | --- | --- |
| `GET` | `/empresa/viajes` | `TripDto[]`; se busca el ID de la URL dentro del listado de la empresa. |
| `GET` | `/empresa/viajes/{id}/eventos` | `EventItemDto[]` (también disponible en `/empresa/viajes/{id}/events`). |

- Los tipos reconocidos son `TRIP_START`, `PARTIAL_LOAD`, `PARTIAL_UNLOAD`, `INCIDENT` y `TRIP_END`.
- Las fechas visibles se formatean en `America/Montevideo` mediante `CargaUi.date(...)`.

## Verificación reproducible

```powershell
.\mvnw.cmd test
node --test tests/web/auth.test.cjs tests/web/nueva-guia.test.cjs tests/web/w11-w12.test.cjs
```
