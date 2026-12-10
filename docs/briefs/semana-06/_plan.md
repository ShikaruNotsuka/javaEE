# Semana 6 (martes 17/11 – domingo 22/11): los CU al 100 % y la entrega

## Estado al miércoles 18/11

Lo que se ve en el repositorio al 18/11 (PR mergeados y ramas). Lo que pasa en Antel no queda en el repo: cada uno confirma lo suyo en el grupo.

| Tarea | Responsable | Estado |
|---|---|---|
| AN1 | Nicolás H | Sin novedades en el repo; confirmar en el grupo |
| AN3 | Juan | En curso (`chore/deploy-antel`, sin subir) |
| N3 (CU-14) | Nicolás H | ✅ Mergeado (#90) |
| CU-18b · N5 · N9 · seed | Mateo | ✅ Mergeados (#89) |
| Ramas viejas | Mateo | ⏳ Quedan 4 (`feature/datos-demo`, `feature/datos-prueba-roles`, `feature/migracion-habilitaciones`, `feature/new.guide+entities-sparano`) |
| DESC-a | Lucas | ⏳ Entró con el #93 y se revirtió con el #94; hay que volver a presentarlo |
| CU-18c | Nicolás C | Sin rama todavía |
| KC1 | Juan | Sin rama todavía |
| CU-21a · CU-21b | Mateo | ✅ Mergeados (#89), adelantados |
| CU-15c | Dámaso | ✅ Mergeado (#95): el mock usa el endpoint nuevo y se retiró `/tracking-spike` |
| N2t | Dámaso | ✅ Mergeado (#95) |
| CU-07c | Lucas | Casi resuelto por el #88 y el #91; falta revisar contra la letra y anotarlo |
| DESC-b | Lucas | Pendiente (depende de DESC-a) |
| FT | Nicolás C | Sin rama todavía |
| CU-15b | Nicolás H | En el #92, con conflictos en `mocks/tracking.py` por el #95 |
| KC-AN | Juan | Pendiente (depende de KC1) |
| O1 | Dámaso | Parcial: hay `correlationId`; faltan logs JSON, métricas y el ADR |
| P1 | Dámaso | Parcial: está `mocks/load_test_tracking.py`; falta `docs/performance.md` |

Además:
- el #86, el #87, el #88 y el #91 ya están en `main`, así que lo "pendiente de semanas anteriores" sobre esos PR quedó resuelto;
- el #76 sigue abierto y hay que cerrarlo (queda obsoleto con Keycloak).

**Entrega final: lunes 23/11.** El domingo 22 queda solo para arreglos. Lo que no esté mergeado y probado el **sábado 21 a la noche** no entra.

## Lo que dijo el profesor (monitoreo del 16/11)

El avance quedó en **64 de 78 puntos (82 %)**. Cada CU vale 3 puntos.

- **Los opcionales no se hacen.** Quedan afuera la firma de las actas y MongoDB.
- **La prioridad es terminar al 100 % los CU**, para que el sistema funcione completo.
- **Pedidos concretos:**

| CU | Nota | Qué hay que hacer |
|---|---|---|
| CU-07 Consultar pesajes | 2/3 | Completar y escribir casos de prueba funcionales |
| CU-08 Exceso de carga | 3/3 | Casos de prueba funcionales |
| CU-09 Sin habilitación vigente | 3/3 | Casos de prueba funcionales |
| CU-10 Viaje sin guía | 3/3 | Casos de prueba funcionales |
| **Presentar descargo** (responsable) | **0/3** | **Implementarlo de cero** |
| CU-01 gub.uy | 2/3 | **Cambiar gub.uy por Keycloak** |
| CU-13 Gestionar nodos | 2/3 | Completar |
| CU-14 Autenticarse como nodo | 2/3 | Completar |
| CU-15 Enviar información del nodo | 1/3 | Completar |
| CU-18 Parametrización | 2/3 | Completar |
| CU-21 Fiscalización de permisos | 1/3 | Mateo, con su trabajo atrasado |
| CU-24 Información pública | 1/3 | Ya está completo; mostrarlo bien en la demo |

## Objetivo

1. **Todos los CU en 3/3**, con la demo de punta a punta.
2. **Casos de prueba funcionales** de CU-07 a CU-10, escritos y automatizados.
3. **La nube de Antel funcionando.**
4. **Lo que pide la entrega:**
   - la observabilidad;
   - la prueba de performance.

   No se hacen esta semana:
   - el pipeline de GitLab, porque el profesor no lo pidió;
   - el documento de arquitectura, que se actualiza más adelante;
   - la demo de punta a punta en Antel (AN4).

## Asignación

| Persona | Esta semana | Puntos |
|---|---|---|
| Juan | KC1 CU-01 con Keycloak · AN3 `carga-app` en Antel · KC-AN Keycloak en Antel · coordinación y merges | 6 |
| Nicolás H | AN1 base y mocks en Antel · N3 CU-14 · CU-15b reintento | 6 |
| Nicolás C | CU-18c desvío de ruta · FT casos de prueba de CU-07 a CU-10 | 6 |
| Dámaso | CU-15c cierre con N3 · N2t tests · O1 observabilidad · P1 performance | 7 |
| Lucas | DESC-a API del descargo · DESC-b pantallas del descargo · CU-07c | 6 |
| Mateo | Lo atrasado (CU-18b · N5 · N9) para el miércoles · CU-21a/b | 7 |

## Tareas y responsables

| Código | Tarea | CU | Responsable | Pts | Fecha límite |
|---|---|---|---|---|---|
| AN1 | PostgreSQL y mocks en Antel, con todas las migraciones | — | Nicolás H | 2 | ⚠️ martes |
| AN3 | `carga-app` en Antel, por HTTPS y con el primer administrador | — | Juan | 2 | ⚠️ miércoles |
| N3 | Credencial del nodo, `@NodeAuthenticated` y su filtro | CU-14 | Nicolás H | 2 | ⚠️ miércoles |
| CU-18b | Pantalla de parametrización (atrasada) | CU-18 | Mateo | 1 | ⚠️ miércoles |
| N5 | Mock de tracking con credencial y `seed-nodes.sql` (atrasada) | CU-15 | Mateo | 1 | ⚠️ miércoles |
| N9 | `SCALE_CLIENT_KEY` del central ante las balanzas (atrasada) | CU-07 | Mateo | 1 | ⚠️ miércoles |
| DESC-a | API del descargo: plazo, presentación y estados | Descargo | Lucas | 3 | ⚠️ miércoles |
| CU-18c | Detección de desvío de ruta con IDE y OSRM | CU-18 | Nicolás C | 3 | ⚠️ jueves |
| KC1 | Keycloak en el compose y login por OIDC | CU-01 | Juan | 3 | jueves |
| CU-21a | API de fiscalización de permisos | CU-21 | Mateo | 2 | jueves |
| CU-15c | Ingesta autenticada como nodo y retiro de `/tracking-spike` | CU-15 | Dámaso | 2 | jueves |
| N2t | Tests de la API de nodos | CU-13 | Dámaso | 1 | jueves |
| CU-07c | Completar CU-07 | CU-07 | Lucas | 1 | jueves |
| DESC-b | Pantalla del descargo del responsable y descargo en la bandeja del funcionario | Descargo | Lucas | 2 | viernes |
| FT | Casos de prueba funcionales de CU-07 a CU-10, documentados y automatizados | CU-07 a CU-10 | Nicolás C | 3 | viernes |
| CU-21b | Pantalla "Fiscalización" | CU-21 | Mateo | 2 | viernes |
| CU-15b | Reintento en el mock de tracking | CU-15 | Nicolás H | 2 | viernes |
| KC-AN | Keycloak en Antel | CU-01 | Juan | 1 | viernes |
| O1 | Observabilidad: logs estructurados, métricas y traza de un flujo | — | Dámaso | 2 | viernes |
| P1 | Prueba de performance con informe | — | Dámaso | 2 | sábado |

## Dependencias

```mermaid
flowchart LR
  AN1["AN1 Base y mocks en Antel<br/>(Nicolás H) ★ martes"]
  AN3["AN3 carga-app en Antel<br/>(Juan) ★ miércoles"]
  N3["N3 CU-14 Auth del nodo<br/>(Nicolás H) ★ miércoles"]
  CU15c["CU-15c Ingesta como nodo<br/>(Dámaso)"]
  N5["N5 Mock con credencial<br/>(Mateo) ★ miércoles"]
  DESCa["DESC-a API del descargo<br/>(Lucas) ★ miércoles"]
  DESCb["DESC-b Pantallas del descargo<br/>(Lucas)"]
  KC1["KC1 Keycloak<br/>(Juan)"]
  CU18c["CU-18c Desvío de ruta<br/>(Nicolás C)"]
  KCAN["KC-AN Keycloak en Antel<br/>(Juan)"]
  CU07c["CU-07c Completar CU-07<br/>(Lucas)"]
  FT["FT Pruebas CU-07 a CU-10<br/>(Nicolás C)"]

  AN1 --> AN3
  N3 --> CU15c & N5
  DESCa --> DESCb
  KC1 --> KCAN
  CU07c --> FT
  CU18c --> FT
```

`──►` bloquea · ★ hacer primero.

## Diseño de lo nuevo

### Presentar descargo (Lucas, la API y las pantallas)

La tabla `defense_statement` ya existe desde la migración inicial (un descargo por caso, con la empresa, el texto y la fecha). Falta todo lo demás.

- **El plazo:**
  - al detectarse un caso, se le fija `deadline_at`, con un plazo de días configurable en la parametrización (`DEFENSE_PERIOD_DAYS`);
  - el valor por defecto sale de la letra.
- **Los estados:**
  - un caso detectado queda **en plazo de descargo** (`IN_RESPONSE_PERIOD`);
  - el responsable lo ve en su bandeja.
- **La presentación:**
  - `POST /inspection-cases/{id}/defense`, solo para `RESPONSIBLE`;
  - el EJB valida que el caso sea de un vehículo de su empresa, que esté dentro del plazo y que no tenga ya un descargo;
  - queda registrado en `inspection_case_action`.
- **La resolución:**
  - el funcionario ve el descargo en el detalle del caso (CU-23) antes de confirmar o desestimar;
  - si el plazo sigue abierto y no hay descargo, la confirmación se rechaza.
- **Si hace falta una migración** (por ejemplo, el parámetro del plazo), es la `000010`.

### CU-01 con Keycloak (Juan, en el compose y en Antel)

Keycloak reemplaza a gub.uy como proveedor de identidad. Se mantiene el mismo flujo OIDC que ya existe (`/auth/gubuy/login`, `callback` y `exchange`).

- **Compose:**
  - servicio `carga-keycloak` (Keycloak 26, `start-dev`, puerto 8081);
  - un realm `carga-uy` importado desde un JSON del repo, con:
    - el cliente de `carga-app`;
    - usuarios de prueba con el atributo `numero_documento`, iguales a los del seed;
    - un *mapper* que pone ese atributo en el token.
- **Código:**
  - las URL de autorización, token y userinfo dejan de estar fijas en `GubUyAuthService` y salen del *issuer* (`OIDC_ISSUER`), con `OIDC_CLIENT_ID` y `OIDC_CLIENT_SECRET`;
  - la lectura de la cédula del #87 se mantiene, porque Keycloak devuelve el mismo claim.
- **Sin secretos en el repo:** el secreto del cliente de desarrollo es solo de desarrollo, y en Antel va como secreto del panel.
- **El #76** (emulador de gub.uy) queda obsoleto y se cierra.

### Desvío de ruta, CU-18c (Nicolás C)

Hoy el umbral `ROUTE_DEVIATION_TOLERANCE_KM` se puede cambiar, pero ninguna regla lo usa. El cálculo sigue calles y rutas reales, no una línea recta.

- **Direcciones (IDE):**
  - al crear la guía, se geocodifican el origen y el destino con `direcUnica` de IDE y se guardan las coordenadas en `guide`;
  - IDE no da rutas: sus servicios de ruta devuelven coordenadas vacías.
- **Ruta (OSRM):**
  - una vez por viaje se pide la ruta a OSRM y se guarda la polilínea en `trip_route`;
  - en desarrollo se usa el servidor público, con la URL configurable (`ROUTING_URL`).
- **Regla `ROUTE_DEVIATION`:**
  - por cada posición, la distancia mínima a la polilínea;
  - si supera el umbral vigente, se crea un caso por viaje, con la evidencia.
- **Modo degradado:** si IDE u OSRM fallan, la regla se saltea para ese viaje y queda un aviso en el log.
- **Migración:** la `000011`.

### Casos de prueba funcionales de CU-07 a CU-10 (Nicolás C)

- **El documento** (`docs/pruebas/fiscalizacion-automatica.md`), con cada caso escrito así:
  - el id;
  - la precondición, con los datos;
  - los pasos;
  - el resultado esperado;
  - el resultado obtenido.
- **Los caminos a cubrir:**
  - CU-07: pesaje correcto, balanza caída (modo degradado) y pesaje duplicado;
  - CU-08: por debajo del umbral, en el umbral, por encima, y después de cambiar el umbral (CU-18);
  - CU-09: permiso vigente, vencido e ITV vencida;
  - CU-10: viaje con guía y movimiento sin viaje;
  - desvío de ruta: dentro y fuera del umbral, y después de cambiarlo.
- **La automatización:** los mismos casos como tests de integración, con los datos de `seed-fiscalizacion.sql`.

## Recorrido de la demo (en local, con `docker compose up`)

1. **Administrador:**
   - da de alta un nodo de tracking y copia la credencial (CU-13);
   - cambia el umbral de exceso de carga, el de desvío de ruta y el plazo de descargo (CU-18).
2. **Nodo:**
   - el mock manda posiciones con su credencial (CU-14 y CU-15);
   - con el central caído las guarda y las reenvía cuando vuelve;
   - un viaje se sale de la ruta y, con el umbral nuevo, se genera el caso de desvío (CU-18c).
3. **Balanza:** el central consulta los pesajes (CU-07) y genera los casos (CU-08 a CU-10) con el umbral nuevo.
4. **Responsable:** ve el caso de su vehículo y **presenta el descargo** dentro del plazo.
5. **Funcionario:**
   - ve el monitoreo (CU-22);
   - revisa los permisos y la ITV de cada empresa (CU-21);
   - lee el descargo y confirma o desestima el caso (CU-23).
6. **Chofer:** entra desde la app y ve su viaje.
7. **Autoridad:** el dashboard muestra las infracciones confirmadas sobre las detectadas (CU-19).
8. **Ciudadano:**
   - entra con **Keycloak** (CU-01);
   - consulta la información pública (CU-24) y valida el permiso de una empresa (CU-25).

## Reglas de la semana

- **Todo entra por PR**, nada directo a `main`. Ya no hace falta una revisión aprobada para mergear.
- **Probar `main` después de cada merge:** que compile, que pasen los tests y, si entró una migración, levantar una base nueva (`docker compose down -v`).
- **Migraciones nuevas, nunca editar las existentes.**
  - La `000010` es de Lucas (descargo) y la `000011` de Nicolás C (desvío de ruta).
  - Quien necesite otra avisa en el grupo antes de abrir el PR.
  - Nicolás H aplica cada una en Antel.
- **Sin secretos en el repo:** `JWT_SECRET`, el secreto del cliente de Keycloak y la clave de las balanzas van en `.env` o en el panel de Antel.
- **Cada responsable escribe el ADR de su parte** en `docs/adr/` para cuando se actualice el documento de arquitectura.
- **Validar el rol también en el EJB.**
- **Desde el sábado a la noche, `main` queda congelado:** el domingo solo entran arreglos.
