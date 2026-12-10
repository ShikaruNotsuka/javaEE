# Contribuir a carga.uy

## Ramas

Crear una rama desde `main` para cada tarea.

Ejemplos:

```text
feature/abm-vehiculos
feature/gestion-viajes
feature/fiscalizacion
fix/validacion-permiso
docs/casos-de-uso
```

## Antes de subir cambios

```bash
mvn clean verify
```

El build debe terminar correctamente.

## Commits

Usar mensajes cortos y descriptivos:

```text
feat: agregar alta de vehiculos
fix: corregir validacion de ITV
docs: actualizar CU de solicitudes
chore: actualizar configuracion Maven
```

## Pull Requests

1. Actualizar la rama con `main`.
2. Verificar `mvn clean verify`.
3. Abrir PR explicando qué se cambió.
4. Evitar mezclar tareas distintas en un mismo PR.

## Secretos

Nunca subir:

- `.env`
- contraseñas de bases de datos
- claves `service_role`
- tokens de GitHub
- configuraciones locales con credenciales
