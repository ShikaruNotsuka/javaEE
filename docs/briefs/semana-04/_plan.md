# Semana 4 (viernes 6/11 – domingo 8/11) — Nube de Antel y fiscalización

**Monitoreo: lunes 9/11. Reunión obligatoria: sábado 7/11. Entrega final: en unos 10 días.**

La semana tiene tres días. Las tareas son **prioridad para el sábado** y, como máximo, **para el domingo a la noche**: todo mergeado (con al menos una revisión) y probado en Docker para el lunes.

> ⏸️ **Nube de Antel en pausa.** El código proporcionado por el profesor no funciona, así que el despliegue en Antel (A2 a A6) queda en pausa hasta que se resuelva. La demo del lunes se hace en **Docker local**. Sigue A1 (imagen configurable), para que el despliegue salga rápido cuando se destrabe.

## Cómo terminó la semana 3

- ✅ Cadena de habilitación completa en `main`, probada en Docker (26 de 26 pasos): el administrador da de alta funcionarios, el funcionario aprueba empresas, el responsable vincula choferes y el administrador desactiva cuentas, con auditoría.
- ✅ Backoffice con login propio y menú por rol, API del administrador, mocks de nodos y detalle del viaje.
- ⚠️ Todo se mergeó sin aprobación de un revisor. Desde esta semana: **ningún PR se mergea sin una revisión aprobada**.

## Objetivo

1. **6 casos de uso nuevos** funcionando: CU-07, CU-08, CU-09, CU-10, CU-24 y CU-25.
2. **Nube de Antel (⏸️ en pausa)**: con PostgreSQL de Antel (sin Supabase) y los mocks también en Antel, en un servicio aparte. Esta semana solo se deja lista la imagen (A1).
3. **Decisiones pendientes resueltas y documentadas**: CU-11/12/20, CU-13/14 y CU-01.
4. **Correcciones**: lo que quedó de semanas anteriores (sección "Pendiente" de cada brief).

## Estado de los casos de uso (documento de arquitectura, 25 CU)

| Estado | Casos de uso |
|---|---|
| ✅ Hechos | CU-02, CU-03, CU-04, CU-05, CU-06, CU-11, CU-12, CU-16, CU-17 |
| 🟡 Parciales | CU-15 (spike de tracking por JMS), CU-20 (solo el listado de empresas del funcionario) |
| 🎯 Esta semana | CU-07, CU-08, CU-09, CU-10, CU-24, CU-25 · extra: CU-19 |
| 🧭 A decidir esta semana | CU-01 (gub.uy), CU-13 y CU-14 (nodos), CU-11/12/20 (empresas) |
| 📅 Semana 5 | CU-15, CU-18, CU-21, CU-22, CU-23 (y la nube de Antel, si se destraba) |

El sábado, en la reunión, **verificamos juntos los casos de uso hechos** y unificamos esta lista.

## Asignación

| Persona | Rol | Esta semana |
|---|---|---|
| Juan | Nube + decisiones | A1 (imagen configurable) · A3, A5, A6 en pausa · decisión CU-11/12/20 · decisión CU-01 |
| Nicolás Hernández | Nube + decisiones | A2 y A4 en pausa · sacar Supabase del repo · decisión CU-13/14 · B8 tests del filtro |
| Nicolás Correa | Fiscalización | F0 modelo de casos · CU-08 · CU-09 · CU-10 |
| Dámaso | Integraciones | CU-07 balanzas con modo degradado · base de la ingesta de tracking para CU-15 |
| Lucas | Web pública | CU-24 listados públicos · CU-25 validación de permisos |
| Mateo | Datos + reportes | F1 datos de prueba de fiscalización · CU-19 dashboard de la autoridad (extra) |

## Tareas y responsables

| Código | Tarea | Responsable | Fecha límite |
|---|---|---|---|
| A0 | Códigos de Antel | — | ⚠️ los tenemos, pero el código del profesor no funciona |
| A1 | Imagen de `carga-app` configurable por variables de entorno | Juan | sábado |
| A2 | PostgreSQL en Antel: base, migraciones y primer administrador | Nicolás H | ⏸️ en pausa |
| A3 | Despliegue de `carga-app` en Elastic Cloud de Antel | Juan | ⏸️ en pausa |
| A4 | Mocks (balanza, tracking, PDI) en Antel, como servicio aparte | Nicolás H | ⏸️ en pausa |
| A5 | App y web contra la nube (HTTPS) | Juan | ⏸️ en pausa |
| A6 | Prueba de punta a punta en la nube y guía de despliegue | Juan | ⏸️ en pausa |
| R1 | Decisión CU-11/12/20: empresas (solicitud, aprobación y ABM del funcionario) | Juan | sábado (reunión) |
| R2 | Decisión CU-13/14: gestión y autenticación de nodos | Nicolás H | sábado (reunión) |
| R3 | Decisión CU-01: gub.uy emulado o real | Juan | sábado (reunión) |
| F0 | Modelo de casos de fiscalización (migración `000004` y entidades) | Nicolás C | ⚠️ viernes |
| CU-08 | Detectar exceso de carga | Nicolás C | domingo |
| CU-09 | Detectar vehículo sin habilitación vigente | Nicolás C | domingo |
| CU-10 | Detectar viaje sin guía | Nicolás C | domingo |
| CU-07 | Consultar pesajes de las balanzas, con modo degradado | Dámaso | ⚠️ sábado |
| CU-24 | Listados de información pública | Lucas | domingo |
| CU-25 | Validación de permisos de empresas | Lucas | domingo |
| F1 | Datos de prueba de fiscalización | Mateo | sábado |
| CU-19 | Dashboard de la autoridad con exportación (extra) | Mateo | domingo |

## Dependencias

```mermaid
flowchart LR
  F0["F0 Modelo de casos<br/>(Nicolás C) ★ viernes"]
  CU07["CU-07 Balanzas<br/>(Dámaso) ★ sábado"]
  F1["F1 Datos de prueba<br/>(Mateo)"]
  CU08["CU-08 Exceso de carga"]
  CU09["CU-09 Sin habilitación"]
  CU10["CU-10 Viaje sin guía"]
  A2["A2 PostgreSQL Antel<br/>(Nicolás H)"]
  A3["A3 Despliegue Antel<br/>(Juan)"]
  A6["A6 Prueba en la nube<br/>(Juan)"]
  CU19["CU-19 Dashboard<br/>(Mateo)"]

  F0 --> F1 & CU08 & CU09 & CU10 & CU19
  CU07 --> CU08 & CU10
  A2 --> A3 --> A6
  CU08 & CU09 & CU10 --> A6
```

`──►` bloquea · ★ hacer primero.

- **F0 el viernes**: Nicolás C publica la migración y las entidades de los casos (usando de base `feature/modelo-fiscalizacion` de Mateo). De eso dependen las detecciones, los datos de prueba y los indicadores de infracciones del dashboard.
- **CU-07 el sábado**: sin pesajes guardados en `weighing`, CU-08 y CU-10 solo se pueden probar con los datos de Mateo.
- **Antel está en pausa**: cuando se destrabe, se despliega `main` como esté en ese momento; nada de lo demás depende de la nube.

## Plan de respaldo

1. **F0 no está el viernes a la noche** → las detecciones arrancan con las tablas que ya existen (`inspection_case`, `inspection_case_action`) y la migración nueva se agrega después.
2. **CU-07 no está el sábado** → CU-08 y CU-10 se prueban con pesajes cargados por los datos de prueba (F1).
3. **La nube de Antel sigue sin funcionar el lunes** → la demo se hace en Docker local y el despliegue pasa a la semana 5. Si Elastic Cloud no corre el contenedor directamente, desplegar el EAR en un WildFly del panel de Antel, con la misma configuración por variables de entorno.
4. **CU-19 no llega** → pasa a la semana 5 sin afectar la meta de los 6 casos de uso.

## Demo del monitoreo (lunes 9/11)

1. Abrir la web **en Docker local** (o en Antel, si se destrabó): el administrador entra al backoffice.
2. Repetir la cadena de la semana 3: funcionario, solicitud de empresa, aprobación, chofer y viaje.
3. **CU-07**: el central consulta la balanza (mock) y guarda el pesaje; con la balanza caída, el sistema sigue funcionando.
4. **CU-08 a CU-10**: un pesaje con exceso, un vehículo con ITV vencida y un pesaje sin viaje generan sus casos de fiscalización.
5. **CU-24 y CU-25**: un visitante sin cuenta consulta los listados públicos y valida los permisos de una empresa.
6. (Extra) **CU-19**: la autoridad ve los indicadores y exporta a CSV.

## Reglas de la semana

- **Una revisión aprobada antes de mergear.** El autor no mergea su propio PR sin esa aprobación.
- **Migraciones nuevas, nunca editar las existentes.** Esta semana entra la `000004` (Nicolás C). Si alguien más necesita una, usa la `000005` en adelante y avisa.
- **Probar `main` en Docker después de cada merge.**
- **Sin secretos en el repo**: las credenciales de Antel, la base y `JWT_SECRET` van en el panel de Antel o en `.env`, nunca en Git.
- **Nombres en inglés** en clases, variables y campos del JSON.

## Semana 5

CU-15 (tracking definitivo), CU-18 (parametrización de la fiscalización), CU-21 (fiscalización de permisos), CU-22 (monitoreo de viajes) y CU-23 (gestión de casos: bandeja, descargo y resolución), y el despliegue en Antel si se destraba. CU-18, CU-21 y CU-23 son de Nicolás C.

## Pendientes a no olvidar

- **GitLab de FING** con pipeline (compilación, tests y análisis estático) en estado exitoso para la entrega final.
- **Observabilidad**: logs estructurados, métricas y trazado distribuido de un flujo.
- **Prueba de performance** con su informe.
- **Documento de arquitectura**: actualizar los actores de CU-11 y CU-12 (sale de R1) y el registro de decisiones (5 a 8 ADR).
- Decisiones abiertas: unidad de peso (kg o toneladas) y regla de "chofer ocupado".
