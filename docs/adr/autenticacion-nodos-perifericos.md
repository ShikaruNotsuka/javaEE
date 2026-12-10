# ADR 03: Autenticación de los nodos periféricos (CU-14)

## Estado
* **Aceptado** (2026-11-07, reunión del grupo). Implementado en la semana 5 (N1 #85, N3 #90).
* Detalle del diseño: [`docs/decision-nodos.md`](../decision-nodos.md). Contrato: [`docs/api/nodos-perifericos.md`](../api/nodos-perifericos.md), sección 4.

## Contexto
Los nodos periféricos (balanzas `SCALE` y GPS de tracking `TRACKING`) se comunican con el componente central sin una persona detrás. Antes de CU-14 (#90), la ingesta de tracking:
* se autenticaba con el **JWT de un usuario** (incluso de un administrador), mezclando máquinas con personas;
* tomaba el id del nodo **del id del usuario** o del cuerpo del pedido, así que cualquiera con un token podía mandar posiciones en nombre de cualquier nodo;
* no tenía forma de desactivar un nodo concreto ni de saber si seguía comunicándose.

Hacía falta que cada nodo tuviera una **identidad propia**, revocable, que el servidor pudiera validar contra la base en cada pedido (mismo criterio que U3 para las personas).

## Decisión
Se adopta una **credencial (API key) por nodo**:

* **Formato:** `<nodeId>.<secreto>`. El secreto son 32 bytes aleatorios (`SecureRandom`) en Base64 URL.
* **Almacenamiento:** en la base se guarda solo el **hash SHA-256** del secreto (`peripheral_node.credential_hash`), nunca el secreto. La comparación es en tiempo constante (`MessageDigest.isEqual`).
* **Ciclo de vida:** la genera el administrador al crear el nodo (`POST /admin/nodos`) o al regenerarla. Se muestra **una sola vez**; la anterior deja de servir al instante. Un nodo se **desactiva** (baja lógica), no se borra.
* **Transporte:** cabecera `Authorization: Node <id>.<secreto>`, siempre por HTTPS en Antel.
* **Validación:** un filtro propio, `NodeAuthenticationFilter`, en los endpoints marcados con `@NodeAuthenticated(PeripheralNodeType)`. Deja un `NodePrincipal` en el `SecurityContext` y actualiza `last_seen_at`. El filtro JWT (`AuthenticationFilter`) saltea esos endpoints: **un nodo nunca usa un JWT y una persona nunca usa una credencial de nodo**.
* **El nodo sale de la credencial, nunca del cuerpo.** Con "GPS por camión", cada nodo `TRACKING` está asociado a un vehículo (`peripheral_node.vehicle_id`) y solo puede reportar las posiciones de ese camión.

| Situación | Respuesta |
|---|---|
| Falta la cabecera o no tiene el formato `Node <id>.<secreto>` | 401 `MISSING_NODE_CREDENTIAL` |
| El nodo no existe o el secreto no coincide (no se distingue, a propósito) | 401 `INVALID_NODE_CREDENTIAL` |
| El nodo está desactivado (solo si el secreto era correcto) | 401 `NODE_DISABLED` |
| El nodo es de otro tipo que el que pide el endpoint, o el GPS reporta un camión que no es el suyo | 403 `FORBIDDEN` |

Para las balanzas (el central es el que llama), el central se identifica con su propia clave (`SCALE_CLIENT_KEY`, N9), y la balanza con HTTPS y su `base_url` registrada.

## Justificación
1. **Identidad propia por nodo:** cada equipo tiene su credencial; desactivar o rotar uno no afecta a los demás ni a los usuarios.
2. **El servidor decide con la base:** el estado del nodo se lee en cada pedido, igual que la cuenta de una persona (U3). Desactivar un nodo tiene efecto en el siguiente pedido.
3. **SHA-256 alcanza:** el secreto es aleatorio y largo, no una contraseña humana. PBKDF2 sería innecesariamente lento: un GPS manda una posición cada 5 segundos.
4. **Pocas piezas nuevas:** una clase de utilidades (`NodeCredentials`), un servicio (`NodeAuthService`), una anotación y un filtro. Simple de usar en el mock.

## Alternativas descartadas
* **JWT de servicio con rol `NODE`:** reusaba el filtro actual, pero mezcla máquinas con personas en `app_user`. Un token largo es peligroso si se filtra, uno corto hay que renovarlo, y rotar `JWT_SECRET` desconectaría todos los nodos a la vez.
* **Client credentials (OAuth2: id + secreto → token corto):** es el estándar, pero agrega endpoints y lógica de renovación en cada nodo. Demasiado para el tiempo del proyecto.
* **Certificados cliente (mTLS):** es la opción más fuerte, pero depende de la infraestructura de Antel (el HTTPS lo termina el balanceador compartido) y de instalar y renovar un certificado en cada equipo. Demasiado para el tiempo del proyecto.

## Consecuencias
* **Positivas:**
  * los nodos ya no pueden suplantarse entre sí ni elegir su id en el cuerpo;
  * `last_seen_at` permite detectar nodos en silencio (por ejemplo, para marcar un viaje como "sin señal");
  * la misma anotación sirve para futuros endpoints de nodo.
* **A tener en cuenta:**
  * la credencial es un secreto del equipo: va en una variable de entorno o un archivo protegido, nunca en el código ni en logs;
  * no hay que mezclar endpoints de personas (`@RolesAllowed`) y de nodos (`@NodeAuthenticated`) en la misma clase: si la clase tiene `@NodeAuthenticated`, se ignoran los `@RolesAllowed` de sus métodos;
  * el nodo reenvía las posiciones que no recibieron respuesta (CU-15b, entrega "al menos una vez"), así que el central tiene que descartar repetidos: `tracking_position` tiene `unique (vehicle_id, recorded_at)` y el MDB inserta con `on conflict do nothing`.

## Implementación
| Pieza | Dónde |
|---|---|
| Credenciales (generar, hashear, separar, comparar) | `carga-common`: `NodeCredentials` |
| Validación contra la base y `last_seen_at` | `carga-ejb`: `NodeAuthService` / `NodeAuthBean` |
| Anotación, filtro y principal | `carga-web`: `@NodeAuthenticated`, `NodeAuthenticationFilter`, `NodePrincipal`, `NodeSecurityContext` |
| Alta y regeneración de la credencial | `carga-ejb`: `NodeManagementBean` (CU-13) |
| Columnas de la base | Migraciones `000008` y `000009` |
| Tests | `NodeCredentialsTest`, `NodeAuthBeanTest`, `NodeAuthenticationFilterTest` |