# Semana 5 (miércoles 11/11 – domingo 15/11) — Nube de Antel, fiscalización completa y nodos

**Monitoreo: lunes 16/11. Entrega final: la semana siguiente.**

Es la última semana con casos de uso nuevos. Todo tiene que estar mergeado (con una revisión aprobada) y probado para el **sábado 14/11 a la noche**. El domingo queda para arreglos y la prueba de punta a punta en la nube.

## Cómo terminó la semana 4

- ✅ En `main`:
  - CU-08, CU-09 y CU-10 (motor de detección, #56);
  - CU-07 con modo degradado (#59, #61);
  - CU-24 y CU-25 (#60);
  - CU-19, dashboard de la autoridad (#63);
  - datos de prueba de fiscalización (#62);
  - tests del filtro de autenticación (#65, #66);
  - scripts de PostgreSQL para Antel y guía de despliegue (#67, `docs/DEPLOY-NUBE.md`);
  - CU-11, CU-12 y CU-20 de empresas (#68, #70).
- ✅ La decisión de nodos está escrita (`docs/decision-nodos.md`, #57). De ahí salen las tareas N1 a N9.
- ⏸️ **Nube de Antel:** quedó en pausa porque el código que dio el profesor no funcionaba. Esta semana Juan y Nicolás H la terminan de configurar.
- ⚠️ **CU-07 no guarda los pesajes:** `WeighingBean.fetchAndSaveWeighings` no lo llama nadie, así que un pesaje de la balanza no dispara CU-08 ni CU-10.
- ⚠️ **`seed-fiscalizacion.sql` inserta casos a mano**, con otros tipos y sin clave de deduplicación. Por eso en la demo aparecen casos repetidos.
- ⚠️ **gub.uy (CU-01) entró directo a `main`, sin PR:**
  - no valida el `state`;
  - manda el JWT en la URL;
  - devuelve el mensaje de la excepción.
- ⚠️ Otra vez hubo PRs mergeados sin revisión aprobada.

## Objetivo

1. **Nube de Antel funcionando**: la base, los mocks y `carga-app` en Antel, con la app y la web contra la nube. La demo del lunes se hace ahí.
2. **5 casos de uso nuevos**: CU-15, CU-18, CU-21, CU-22 y CU-23.
3. **Nodos periféricos**: CU-13 (gestión por el administrador) y CU-14 (autenticación del nodo). Son los que destraban CU-15.
4. **Correcciones**:
   - que CU-07 guarde los pesajes;
   - datos de prueba sin casos insertados a mano;
   - la seguridad de gub.uy.
5. **Para la entrega**: pipeline en el GitLab de FING.

## Estado de los casos de uso (documento de arquitectura, 25 CU)

| Estado | Casos de uso |
|---|---|
| ✅ Hechos | CU-02, CU-03, CU-04, CU-05, CU-06, CU-08, CU-09, CU-10, CU-11, CU-12, CU-16, CU-17, CU-19, CU-20, CU-24, CU-25 |
| 🟡 Parciales | CU-01 (gub.uy, con arreglos de seguridad pendientes), CU-07 (consulta la balanza pero no guarda), CU-15 (spike de tracking) |
| 🎯 Esta semana | CU-15, CU-18, CU-21, CU-22, CU-23 · CU-13 y CU-14 (nodos) · terminar CU-01 y CU-07 |

## Asignación

- **Casos de uso nuevos:** los cinco son de Nicolás C, Lucas, Mateo y Dámaso.
- **Nube de Antel:** la terminan de configurar Juan y Nicolás H. Nicolás H además hace la autenticación de los nodos (CU-14) y el reintento del mock de tracking.
- **Gestión de nodos (CU-13):** se reparte entre Dámaso (API) y Lucas (pantalla).

| Persona | Rol | Esta semana | Puntos |
|---|---|---|---|
| Juan | Nube + entrega | AN3 `carga-app` en Antel · AN4 punta a punta en la nube · CU-01 gub.uy seguro · pipeline de GitLab | 7 |
| Nicolás Hernández | Nube + nodos | AN1 base y mocks en Antel · N1 migración de nodos · CU-14 autenticación del nodo · CU-15 reintento del nodo | 7 |
| Nicolás Correa | Fiscalización | CU-23 gestión de casos (API y bandeja) · CU-18 parametrización (API) | 7 |
| Dámaso | Integraciones | CU-15 ingesta de tracking por nodo · CU-13 API de nodos · balanzas por `base_url` | 7 |
| Lucas | Web del funcionario | CU-22 monitoreo de viajes (API y pantalla) · pantalla de nodos | 7 |
| Mateo | Datos + web | CU-21 fiscalización de permisos (API y pantalla) · CU-18 pantalla · mock con credencial · clave de las balanzas | 7 |

Cada brief tiene además una sección **"Pendiente de semanas anteriores"**, fuera de los puntos, que va primero.

## Tareas y responsables

| Código | Tarea | Responsable | Puntos | Fecha límite |
|---|---|---|---|---|
| AN1 | PostgreSQL y mocks en Antel: base, migraciones, usuarios demo desactivados y mocks aparte | Nicolás H | 2 | ⚠️ jueves |
| AN3 | `carga-app` en Antel: imagen, variables, HTTPS y primer administrador | Juan | 2 | ⚠️ viernes |
| AN4 | App y web contra la nube, prueba de punta a punta en Antel y guía | Juan | 1 | domingo |
| G1 | CU-01: gub.uy seguro (`state`, sin JWT en la URL, errores) | Juan | 2 | viernes |
| E1 | Pipeline en el GitLab de FING (compilación, tests y análisis estático) | Juan | 2 | sábado |
| N1 | Migración `000007` y entidad `PeripheralNode` | Nicolás H | 1 | ⚠️ miércoles |
| N3 | CU-14: credencial del nodo, `@NodeAuthenticated`, `NodeAuthenticationFilter`, `last_seen_at`, tests y contrato | Nicolás H | 2 | ⚠️ viernes (Dámaso la usa) |
| CU-15b | Reintento en el nodo cuando el central no responde | Nicolás H | 2 | sábado |
| CU-23a | Gestión de casos: API de confirmar y desestimar, con resolución y auditoría | Nicolás C | 3 | ⚠️ viernes (Lucas la usa) |
| CU-23b | Bandeja "Infracciones" del funcionario | Nicolás C | 2 | sábado |
| CU-18a | Parametrización: API de umbrales con historial | Nicolás C | 2 | ⚠️ viernes (Mateo la usa) |
| CU-15a | Endpoint de ingesta definitivo autenticado como nodo → JMS (N4) | Dámaso | 3 | sábado |
| N2 | CU-13: API `/admin/nodos` con auditoría, tests y contrato | Dámaso | 3 | viernes |
| N8 | Balanzas: el central toma la URL de cada balanza de `base_url` | Dámaso | 1 | sábado |
| CU-22a | Monitoreo de viajes: API del funcionario | Lucas | 3 | viernes |
| CU-22b | Pantalla "Monitoreo de viajes" | Lucas | 2 | sábado |
| N6 | Pantalla de nodos en el backoffice | Lucas | 2 | sábado |
| CU-21a | Fiscalización de permisos: API de vehículos por empresa | Mateo | 2 | viernes |
| CU-21b | Pantalla "Fiscalización" del funcionario | Mateo | 2 | sábado |
| CU-18b | Pantalla "Parametrización de la fiscalización" en el backoffice | Mateo | 1 | sábado |
| N5 | Mock de tracking con credencial de nodo y `seed-nodes.sql` | Mateo | 1 | sábado |
| N9 | El central manda `SCALE_CLIENT_KEY` a las balanzas y el mock la valida | Mateo | 1 | sábado |

**Extras, si da el tiempo:**
- CU-22c, viaje "sin señal" con `last_seen_at` (Lucas);
- CU-19b, filtros del dashboard por período y tipo de carga (Mateo).

## Dependencias

```mermaid
flowchart LR
  AN1["AN1 Base y mocks en Antel<br/>(Nicolás H) ★ jueves"]
  AN3["AN3 carga-app en Antel<br/>(Juan) ★ viernes"]
  AN4["AN4 Punta a punta en la nube<br/>(Juan)"]
  N1["N1 Migración nodos<br/>(Nicolás H) ★ miércoles"]
  N2["N2 CU-13 API nodos<br/>(Dámaso)"]
  N3["N3 CU-14 Auth del nodo<br/>(Nicolás H) ★ viernes"]
  N5["N5 Mock con credencial<br/>(Mateo)"]
  N6["N6 Pantalla de nodos<br/>(Lucas)"]
  CU15["CU-15 Ingesta de tracking<br/>(Dámaso)"]
  N8["N8 Balanzas por base_url<br/>(Dámaso)"]
  CU23a["CU-23a API de casos<br/>(Nicolás C) ★ viernes"]
  CU22["CU-22 Monitoreo<br/>(Lucas)"]
  CU18a["CU-18a API de umbrales<br/>(Nicolás C) ★ viernes"]
  CU18b["CU-18b Pantalla de umbrales<br/>(Mateo)"]

  AN1 --> AN3 --> AN4
  N1 --> N2 & N3 & N8
  N2 --> N6
  N3 --> CU15 & N5
  CU23a --> CU22
  CU18a --> CU18b
  CU15 & CU22 & CU18b & N6 --> AN4
```

`──►` bloquea · ★ hacer primero.

- **AN1 el jueves y AN3 el viernes:**
  - el viernes la nube tiene que estar arriba con lo que haya en `main`;
  - después se redespliega `main` cada vez que entra algo, así el domingo solo queda probar.
- **N1 el miércoles (primer día):** Dámaso arranca la API de nodos (N2) y las balanzas (N8) sobre esa migración.
- **N3 el viernes:** sin la credencial del nodo, Dámaso no puede cerrar CU-15. Mientras tanto, avanza con:
  - el pendiente de CU-07;
  - la API de nodos (N2).
- **CU-23a y CU-18a el viernes:**
  - Lucas muestra los casos de cada viaje en el monitoreo;
  - Mateo arma la pantalla de umbrales.
  - Hasta entonces, los dos trabajan en modo demo.

## Plan de respaldo

1. **La nube de Antel sigue sin funcionar el viernes a la noche:**
   - se prueba desplegar el EAR en un WildFly del panel de Antel, con las mismas variables de entorno;
   - si tampoco funciona, la demo del lunes se hace en Docker local y se documenta qué falló.
2. **N3 no está el viernes a la noche:**
   - Dámaso deja el endpoint de CU-15 con la validación de la credencial detrás de una interfaz, y la conecta cuando entre N3;
   - el spike `/tracking-spike` se retira recién cuando el endpoint nuevo funcione.
3. **CU-23a no está el viernes** → Lucas muestra en el monitoreo los casos con `GET /inspection-cases?vehicleId=`, que ya existe.
4. **El desvío de ruta de CU-18 no tiene detección**, porque ningún caso de uso lo usa:
   - el parámetro se guarda y se muestra, pero solo el umbral de exceso de carga cambia el resultado de CU-08;
   - hay que dejarlo dicho en la demo.
5. **El pipeline de GitLab no pasa el análisis estático** → se entrega con compilación y tests en verde, y el análisis queda como reporte, sin cortar el pipeline.

## Demo del monitoreo (lunes 16/11, en Antel)

1. **Administrador** (web en Antel, por HTTPS):
   - da de alta un nodo de tracking (CU-13) y ve la credencial una sola vez;
   - cambia el umbral de exceso de carga (CU-18).
2. **Nodo:**
   - el mock de tracking manda posiciones con su credencial (CU-14 y CU-15);
   - con el central caído, las guarda y las reenvía cuando el central vuelve;
   - un nodo desactivado recibe `401`.
3. **Balanza:** el central guarda los pesajes (CU-07) y se generan los casos (CU-08 a CU-10), ya con el umbral nuevo.
4. **Funcionario:**
   - ve el monitoreo de viajes, con pesajes, eventos, guía y casos (CU-22);
   - revisa los vehículos de cada empresa, con su ITV y su permiso (CU-21);
   - confirma una infracción y desestima otra, con motivo (CU-23).
5. **Chofer:** entra desde la app contra la nube y ve su viaje.
6. **Autoridad:** el dashboard refleja las infracciones confirmadas sobre las detectadas (CU-19).
7. **Login con gub.uy** (CU-01), con el servicio emulado.

## Reglas de la semana

- **Una revisión aprobada antes de mergear.** El autor no mergea su propio PR sin esa aprobación. Si nadie revisa en 24 horas, avisar en el grupo.
- **Nada directo a `main`.** Todo entra por PR, incluido lo de gub.uy.
- **Migraciones nuevas, nunca editar las existentes.**
  - La `000007` es de Nicolás H (nodos).
  - Quien necesite otra usa la `000008` en adelante y avisa en el grupo antes de abrir el PR.
  - Cada migración que se mergea se aplica también en Antel con `scripts/migrate-db.ps1` (Nicolás H).
- **Validar el rol también en el EJB**, no solo con `@RolesAllowed` en el resource.
- **Probar `main` después de cada merge:**
  - en Docker, con la base nueva (`docker compose down -v`) si entró una migración;
  - en Antel, después de redesplegar.
- **Sin secretos en el repo**: las credenciales de Antel, la base y `JWT_SECRET` van en el panel de Antel o en `.env`, nunca en Git.
- **Nombres en inglés** en clases, variables y campos del JSON.

## Pendientes para la entrega final

- **Observabilidad**: logs estructurados, métricas y trazado distribuido de un flujo.
- **Prueba de performance** con su informe. Antes, filtrar en el JPQL lo que hoy se filtra en Java en `listCases` y `evaluateAllPending`.
- **Documento de arquitectura**: los CU nuevos como quedaron implementados y el registro de decisiones (5 a 8 ADR).
- **Decisiones abiertas**: la unidad de peso (kg o toneladas) y la regla de "chofer ocupado".
