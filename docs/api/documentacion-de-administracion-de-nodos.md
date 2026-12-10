# Documentación de API: Gestión Administrativa de Nodos Periféricos (CU-13)

Base URL: `/api/admin/nodos`  
Seguridad: Requiere autenticación de administrador (`ADMINISTRATOR`) mediante cabecera `Authorization: Bearer <token>`.

---

## 1. Listar todos los nodos
Obtiene el listado completo de nodos periféricos registrados (cámaras, balanzas y dispositivos de tracking) en el sistema.

* **URL:** `/`
* **Método:** `GET`
* **Autenticación requerida:** Sí (Rol Administrador)

### Respuesta Exitosa (`200 OK`)
> **Nota de Seguridad:** El campo `plainCredential` siempre se omite (`null`) en las consultas de listado estándar.

```json
[
  {
    "id": 1,
    "name": "Balanza Ruta 5 km 45",
    "nodeType": "SCALE",
    "baseUrl": "http://192.168.1.50:8080",
    "active": true,
    "plainCredential": null
  },
  {
    "id": 2,
    "name": "Cámara Peaje Pando",
    "nodeType": "CAMERA",
    "baseUrl": "http://192.168.2.15:8080",
    "active": true,
    "plainCredential": null
  }
]
```

---

## 2. Obtener nodo por ID
Permite consultar los detalles de un nodo específico mediante su identificador único.

* **URL:** `/{id}`
* **Método:** `GET`
* **Parámetros de ruta:** `id` (Long)
* **Autenticación requerida:** Sí (Rol Administrador)

### Respuesta Exitosa (`200 OK`)
```json
{
  "id": 1,
  "name": "Balanza Ruta 5 km 45",
  "nodeType": "SCALE",
  "baseUrl": "http://192.168.1.50:8080",
  "active": true,
  "plainCredential": null
}
```

* **Error `404 Not Found`:** Si el ID especificado no existe.

---

## 3. Crear nuevo nodo
Da de alta un nuevo nodo periférico en el sistema, generando de manera automática un secreto o credencial segura de acceso.

* **URL:** `/`
* **Método:** `POST`
* **Autenticación requerida:** Sí (Rol Administrador)

### Cuerpo de la Solicitud (Request Body)
```json
{
  "name": "Balanza Puerto Montevideo",
  "nodeType": "SCALE",
  "baseUrl": "http://10.0.0.45:8080"
}
```

### Respuesta Exitosa (`201 Created`)
> **CRÍTICO:** `plainCredential` **únicamente se retorna en esta respuesta** y por única vez. El frontend debe mostrar este valor en pantalla para que el operador lo configure físicamente en el dispositivo. En la base de datos solo se persiste el hash seguro y no podrá recuperarse posteriormente.

```json
{
  "id": 3,
  "name": "Balanza Puerto Montevideo",
  "nodeType": "SCALE",
  "baseUrl": "http://10.0.0.45:8080",
  "active": true,
  "plainCredential": "sec_live_9f8b7c6d5e4f3a2b1c0d"
}
```

---

## 4. Actualizar nodo
Modifica los datos descriptivos o la URL base de un nodo existente.

* **URL:** `/{id}`
* **Método:** `PUT`
* **Parámetros de ruta:** `id` (Long)
* **Autenticación requerida:** Sí (Rol Administrador)

### Cuerpo de la Solicitud (Request Body)
```json
{
  "name": "Balanza Puerto Montevideo - Actualizada",
  "baseUrl": "http://10.0.0.46:8080"
}
```

### Respuesta Exitosa (`200 OK`)
Retorna el objeto actualizado con el campo `plainCredential` en `null`.

---

## 5. Cambiar estado (Activar / Desactivar)
Permite habilitar o inhabilitar un nodo periférico de forma lógica dentro de la plataforma.

* **URL:** `/{id}/status`
* **Método:** `PATCH`
* **Parámetros de ruta:** `id` (Long)
* **Parámetro Query:** `active` (boolean: `true` o `false`)
* **Autenticación requerida:** Sí (Rol Administrador)

### Ejemplo de Solicitud
`PATCH /api/admin/nodos/1/status?active=false`

### Respuesta Exitosa (`200 OK` / `204 No Content`)

---

## 6. Rotar credenciales
Genera un nuevo secreto o token de acceso para el nodo, invalidando criptográficamente el anterior.

* **URL:** `/{id}/rotate-credential`
* **Método:** `POST`
* **Parámetros de ruta:** `id` (Long)
* **Autenticación requerida:** Sí (Rol Administrador)

### Respuesta Exitosa (`200 OK`)
> Al igual que en la creación, este endpoint retorna la nueva credencial en texto plano **por única vez**.

```json
{
  "id": 1,
  "name": "Balanza Ruta 5 km 45",
  "nodeType": "SCALE",
  "baseUrl": "http://192.168.1.50:8080",
  "active": true,
  "plainCredential": "sec_live_NEW_TOKEN_xyz123"
}
```

---

## Consideraciones para la UI (Frontend)
1. **Modal de Creación y Rotación:** Al recibir la respuesta de `POST /admin/nodos` o `POST /admin/nodos/{id}/rotate-credential`, se debe desplegar un componente modal con un aviso claro: *"Guarde esta credencial ahora. No se volverá a mostrar"*, acompañado de un botón para copiarla al portapapeles.
2. **Auditoría:** Todas estas operaciones transaccionales quedan registradas automáticamente en la tabla de auditoría del sistema (`audit_log`) bajo los tipos de eventos: `NODE_CREATED`, `NODE_UPDATED`, `NODE_ACTIVATED`, `NODE_DEACTIVATED` y `NODE_CREDENTIAL_ROTATED`.