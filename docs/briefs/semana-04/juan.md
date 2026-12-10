# Brief S4 — Juan — Imagen para Antel + decisiones de empresas y gub.uy

## Contexto

Esta semana el sistema pasa a la **nube de Antel**. Lo hacés con Nicolás H: vos te encargás de la aplicación (imagen, despliegue, app y web contra la nube); él, de la base y de los mocks. Además llevás a la reunión del sábado dos decisiones pendientes: cómo quedan los casos de uso de empresas y qué hacemos con gub.uy.

Tareas **prioritarias para el sábado**; como máximo, el domingo a la noche.

> ⏸️ **Nube de Antel en pausa.** El código proporcionado por el profesor no funciona, así que el despliegue en Antel (A3, A5 y A6 tuyas) queda en pausa hasta que se resuelva. La demo del lunes se hace en **Docker local**. Vos seguís con A1 (para que el despliegue salga rápido cuando se destrabe) y con las decisiones R1 y R3.

## Pendiente de semanas anteriores

- Nada pendiente.

## Tareas

### A1 — Imagen de `carga-app` configurable (sábado)
- Revisar que toda la configuración salga de variables de entorno: conexión a la base, `JWT_SECRET`, URL de la balanza y de la PDI, `BOOTSTRAP_ADMIN_*`.
- Nada de valores de desarrollo dentro de la imagen.
- **Terminado:** la misma imagen levanta en Docker local y en Antel cambiando solo las variables.

### A3 — Despliegue en Elastic Cloud de Antel (⏸️ en pausa)
- Con los códigos que ya tenemos: crear el entorno y desplegar `carga-app` apuntando al PostgreSQL de Antel (A2 de Nicolás H).
- Confirmar con la documentación de Antel si corre el contenedor directamente o si hay que desplegar el EAR en un WildFly del panel (plan de respaldo).
- Secretos solo en el panel de Antel. La mensajería es JMS dentro de WildFly, así que no hace falta RabbitMQ.
- **Terminado:** `https://<antel>/carga-uy/api/health` responde `UP` con la base `UP`.

### A5 — App y web contra la nube (⏸️ en pausa)
- La app apunta a la URL HTTPS de Antel (`carga.apiBaseUrl` en `local.properties` o en un *build type* de la nube).
- La web la sirve el mismo WildFly: revisar que las rutas relativas funcionen con el dominio de Antel.
- **Terminado:** el chofer entra desde el emulador contra Antel y ve su viaje.

### A6 — Prueba de punta a punta en la nube y guía (⏸️ en pausa)
- Repetir la demo de la semana 3 contra Antel y sumar lo nuevo de la semana (CU-07 a CU-10, CU-24 y CU-25).
- Guía corta de despliegue (`docs/deploy-antel.md`): qué variables lleva, cómo se redespliega y cómo se corren las migraciones. Sin secretos.
- **Terminado:** demo del lunes probada en la nube.

### R1 — Decisión: CU-11, CU-12 y CU-20 (sábado, en la reunión)
- Hoy: el ciudadano solicita la empresa y el funcionario la aprueba. El documento de arquitectura dice otra cosa (CU-11 lo hace el funcionario y CU-12 el administrador).
- Llevar una propuesta para:
  - corregir los actores de CU-11 y CU-12 en el documento;
  - el alcance de CU-20, "Gestionar empresas" (ABM del funcionario): alta directa sin solicitud, modificación, baja lógica (`company.active`) y consulta. Agregar empresa queda como *include* de CU-20.
- **Terminado:** decisión escrita en el plan de la semana 5 y documento de arquitectura actualizado.

### R3 — Decisión: CU-01, gub.uy (sábado, en la reunión)
- El mock y la documentación para emularlo ya existen. Decidir si la entrega usa el servicio real de ID Uruguay (testing) o el emulado, y qué falta en el backend en cada caso.
- **Terminado:** decisión escrita, con las tareas para la semana 5 si hace falta.

## Ramas sugeridas
`chore/deploy-antel` · `docs/deploy-antel` · `docs/decisiones-empresas-gubuy`
