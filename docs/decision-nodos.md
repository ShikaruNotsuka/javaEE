# Decisión R2: gestión y autenticación de nodos periféricos (CU-13 y CU-14)

> Semana 4 · Responsable: Nicolás Hernández · Estado: **decidido: opción A** (reunión del 7/11)
> Afecta: CU-15 (tracking definitivo, semana 5), CU-07 (balanzas), `mocks/`, backoffice del administrador.

## 1. Problema

Hasta la semana 5,  el simulador de tracking publicaba posiciones en `POST /tracking-spike/enviar` con el **JWT de un administrador**, pegado a mano:

- **Vence a las 12 h:** el nodo deja de funcionar solo.
- **Usa la identidad de una persona:** si se desactiva ese admin, se caen todos los nodos. Si alguien roba el token, tiene permisos de administrador.
- **El nodo no está identificado:** el `peripheralNodeId` viaja en el cuerpo y nadie lo verifica, así que cualquiera con el token puede hacerse pasar por cualquier nodo.
- **No hay forma de dar de alta, desactivar ni rotar un nodo** sin tocar la base a mano.

Además, con las balanzas, nadie verifica que quien consulta los pesajes sea el central real, ni que quien responde sea la balanza real.

## 2. Alternativas para CU-14 (cómo se autentica un nodo)

| Opción | Cómo funciona | A favor | En contra |
|---|---|---|---|
| **A. Credencial (API key) por nodo** ✅ | El admin crea el nodo y el servidor genera una clave aleatoria. En la base se guarda solo su hash. El nodo la manda en cada pedido | Identidad propia por nodo, sin vencimiento, revocación y rotación inmediatas, no mezcla nodos con usuarios. Simple de implementar en el mock | Hay que guardarla bien en el nodo. Si se pierde, se regenera |
| B. JWT de servicio con rol `NODE` | Un "usuario" por nodo en `app_user`, con un token de larga duración | Reusa el filtro actual | Mezcla máquinas con personas. Un token largo es peligroso si se filtra, y uno corto hay que renovarlo. Rotar `JWT_SECRET` tira todos los nodos |
| C. Client credentials (id + secreto → token corto) | El nodo pide un JWT corto con su credencial y lo renueva | El estándar de OAuth2 | Más endpoints y lógica de renovación en el nodo. Demasiado para el tiempo que queda |
| D. Certificados (mTLS) | Cada nodo tiene un certificado cliente | El más fuerte | Depende de la infraestructura de Antel, que no conocemos (y está en pausa) |

**Propuesta: opción A.** Es la que mejor resuelve los problemas de la sección 1 con menos piezas nuevas.

**Principio general:** cada lado de una comunicación prueba quién es. **El que llama, con una credencial; el que responde, con HTTPS** (su certificado).

| Comunicación | El que llama prueba quién es con... | El que responde prueba quién es con... |
|---|---|---|
| Tracking (GPS → central) | La credencial del nodo (sección 3) | El certificado HTTPS del central |
| Balanza (central → balanza) | La credencial del central (sección 3.5) | El certificado HTTPS de la balanza y su `base_url` registrada |

## 3. Diseño propuesto (CU-14)

### 3.1. La credencial

- **Formato:** `<nodeId>.<secreto>`, donde el secreto son 32 bytes aleatorios (`SecureRandom`) en Base64 URL.
- **En la base solo se guarda el hash SHA-256 del secreto**, nunca el secreto.
  - SHA-256 alcanza porque el secreto es aleatorio y largo, no una contraseña humana. PBKDF2 (lo que usan las contraseñas) sería demasiado lento: un nodo de tracking manda posiciones cada 5 segundos por vehículo.
  - La comparación es en tiempo constante (`MessageDigest.isEqual`).
- **Se muestra una sola vez**, al crear el nodo o al regenerarla. Si se pierde, se regenera, y la anterior deja de servir al instante.
- **Nunca se escribe en logs** ni se devuelve en los listados.

### 3.2. Cómo viaja

```http
POST /carga-uy/api/nodos/tracking/posiciones
Authorization: Node 101.k3J9...xQ
Content-Type: application/json
```

En Antel, siempre por HTTPS.

### 3.3. Cómo se valida (mismo criterio que U3: el servidor decide con la base)

| Situación | Respuesta |
|---|---|
| Falta el header o no tiene el formato `Node <id>.<secreto>` | 401 `MISSING_NODE_CREDENTIAL` |
| El nodo no existe o el secreto no coincide | 401 `INVALID_NODE_CREDENTIAL` (no se distingue cuál de los dos, a propósito) |
| El nodo está desactivado | 401 `NODE_DISABLED` |
| El nodo es de otro tipo que el que pide el endpoint (por ejemplo, una balanza mandando tracking) | 403 `FORBIDDEN` |
| El GPS manda la posición de un vehículo que no es el suyo (si se decide "GPS por camión", punto 7) | 403 `FORBIDDEN` |
| El GPS manda la posición de un vehículo que no es el suyo, o no tiene vehículo asignado (GPS por camión) | 403 `FORBIDDEN` |
| Todo bien | Sigue. **El nodo se toma de la credencial, nunca del cuerpo**, igual que la empresa se toma del token y no del JSON. Se actualiza `last_seen_at` |

### 3.4. Cómo encaja en la seguridad actual

- **Una anotación nueva**, `@NodeAuthenticated(NodeType.TRACKING)`, en los endpoints de ingesta.
- **Un filtro nuevo**, `NodeAuthenticationFilter`, que valida la credencial y deja en el `SecurityContext` un `NodePrincipal` (id, nombre y tipo del nodo).
- **`AuthenticationFilter` (JWT) saltea los endpoints marcados con `@NodeAuthenticated`.** Así un nodo nunca usa un JWT, y una persona nunca usa una credencial de nodo.
- **Se elimina `/tracking-spike/enviar`.** Lo reemplaza el endpoint definitivo de CU-15.

### 3.5. Balanzas (pull: el central es el que llama)

- **El central se identifica ante la balanza** con una credencial propia, en el header `Authorization: Central <clave>`. La clave se configura en `carga-app` por variable de entorno (`SCALE_CLIENT_KEY`), como `JWT_SECRET`: el central no la puede guardar como hash porque tiene que mandarla. Cada balanza guarda el hash y la valida. En el mock, `balanza.py` responde `401` si la clave no coincide.
- **La balanza se identifica ante el central** con HTTPS (su certificado), y porque el central solo consulta la `base_url` registrada por el administrador para ese nodo. HTTPS se configura al desplegar en Antel; en Docker local se usa `http://`.

### 3.6. Nodos en silencio

Con `last_seen_at` (la última vez que el nodo se autenticó), el backoffice puede mostrar si un nodo está "vivo". Por ejemplo: *"el GPS 101 no se comunica hace 20 minutos"*. CU-22 (monitoreo de viajes) lo puede usar para marcar un viaje como "sin señal".

## 4. Diseño propuesto (CU-13: gestión de nodos por el administrador)

Todos los endpoints con `@RolesAllowed(ADMINISTRATOR)`. Las reglas se validan en el EJB y cada cambio va a `audit_log`, igual que en U2.

| Método | Ruta | Qué hace |
|---|---|---|
| `GET` | `/admin/nodos?type=&active=` | Listar nodos (sin secretos), con `last_seen_at` |
| `GET` | `/admin/nodos/{id}` | Ver un nodo |
| `POST` | `/admin/nodos` | Alta `{ "name", "nodeType", "baseUrl", "vehicleId" }` → **201 con la credencial, por única vez**. `baseUrl` es obligatoria para `SCALE` |
| `PUT` | `/admin/nodos/{id}` | Modificar nombre, `baseUrl` o vehículo |
| `PUT` | `/admin/nodos/{id}/estado` | Activar o desactivar `{ "active": false }`: un nodo desactivado se rechaza en el siguiente pedido |
| `POST` | `/admin/nodos/{id}/credencial` | Regenerar la credencial → 200 con la nueva, por única vez. La anterior deja de servir |

- **Un nodo es un equipo concreto**, de un solo tipo: cada balanza de cada peaje es un nodo `SCALE`, y cada dispositivo de rastreo es un nodo `TRACKING`. Si un equipo hiciera las dos cosas, se registra como dos nodos.
- **"Baja" = desactivar (baja lógica).** `weighing` y `tracking_position` referencian al nodo, así que borrarlo rompería el historial de pesajes y posiciones, que es evidencia para fiscalización.
- **Auditoría** (`entity_type = PERIPHERAL_NODE`): `NODE_CREATED`, `NODE_UPDATED`, `NODE_DEACTIVATED`, `NODE_ACTIVATED`, `NODE_CREDENTIAL_ROTATED`.

  ### Cambios en la base (migraciones 000008 y 000009; la 000007 quedó para CU-20)

```sql
alter table peripheral_node
  add column if not exists credential_hash text,
  add column if not exists credential_updated_at timestamptz,
  add column if not exists base_url varchar(300),
  add column if not exists last_seen_at timestamptz,
  add column if not exists created_at timestamptz not null default now(),
  -- solo si se decide "GPS por camión" (punto 7): el vehículo del GPS
  add column if not exists vehicle_id bigint references vehicle(id);

create unique index if not exists uq_peripheral_node_name on peripheral_node (name);
```

## 5. Desarrollo y mocks

- **`mocks/tracking.py`:** en vez de `TRACKING_AUTH_TOKEN` (un JWT), usa `TRACKING_NODE_CREDENTIAL` (`<id>.<secreto>`), que se pasa por el compose desde `.env`.
- **`mocks/balanza.py`:** valida `SCALE_CLIENT_KEY` en el header del central.
- **`scripts/dev/seed-nodes.sql`** (solo desarrollo, como `create-admin.sql`): crea nodos de prueba con credenciales conocidas, documentadas en el script.
- **Sin secretos en el repo** más allá de las credenciales de desarrollo marcadas como tales.

## 6. Tareas propuestas para la semana 5

> Son **solo las que salen de esta decisión** (nodos, CU-13 y CU-14), no todas las de la semana 5. Son una propuesta: el tamaño, el orden y el responsable se definen en el plan de la semana 5.

| Código | Tarea | Tamaño | Depende de |
|---|---|---|---|
| N1 | Migración 000009 y entidad PeripheralNode | S · 1 | — |
| N2 | CU-13: API `/admin/nodos` con auditoría y tests | L · 3 | N1 |
| N3 | CU-14: credencial (generar, hashear, validar), `@NodeAuthenticated`, `NodeAuthenticationFilter`, `last_seen_at` y tests | M · 2 | N1 |
| N4 | Endpoint de ingesta definitivo autenticado como nodo → JMS. Se retira `/tracking-spike` | M · 2 | N3 (con CU-15) |
| N5 | Mock de tracking con credencial de nodo, `seed-nodes.sql` y compose | S · 1 | N3 |
| N6 | Backoffice: pantalla de nodos (alta, estado, regenerar y mostrar la credencial una vez, última comunicación) | M · 2 | N2 |
| N7 | Contrato: actualizar `docs/api/nodos-perifericos.md` (sección de autenticación) y este ADR | S · 1 | — |
| N8 | Balanzas: el central toma la URL de cada balanza de `base_url` (CU-07) | S · 1 | N1 |
| N9 | El central manda `SCALE_CLIENT_KEY` a las balanzas, y `balanza.py` la valida (401 si no coincide) | S · 1 | CU-07 |

Orden: N1 → (N2 y N3 en paralelo) → N4 y N5 → CU-15. N8 y N9 se pueden hacer en cuanto CU-07 esté en `main`.

**Total: 14 puntos**, que hay que repartir entre al menos dos personas.

## 7. Decisiones de la reunión (7/11)

1. ✅ **API key por nodo (opción A).** Implementada en CU-14 (N3): credencial `<id>.<secreto>`, hash SHA-256, `NodeAuthenticationFilter`.
2. ✅ **Baja lógica:** un nodo se desactiva, no se borra, para no romper el historial de pesajes y posiciones.
3. ✅ **N4 junto con CU-15: Dámaso** (CU-15a, ingesta autenticada como nodo → JMS).
4. ✅ **Pantalla del backoffice (N6): Lucas.**
5. ✅ **El central se autentica ante las balanzas en la semana 5: Mateo** (mock con credencial y clave de las balanzas).
6. ✅ **Se agrega `last_seen_at`** (N1, migración `000009`). Se actualiza en cada autenticación correcta.
7. ✅ **GPS por camión.** Cada nodo `TRACKING` está asociado a un vehículo (`peripheral_node.vehicle_id`, solo para nodos `TRACKING`) y solo puede reportar las posiciones de ese camión: si no, 403.