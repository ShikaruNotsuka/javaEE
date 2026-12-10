# Brief S4 — Mateo — Datos de prueba de fiscalización + dashboard

## Contexto

Para mostrar la fiscalización el lunes hacen falta **datos que disparen cada detección**. Esta semana armás esos escenarios (F1) y, como extra, el **dashboard de la autoridad** (CU-19). Tu rama `feature/modelo-fiscalizacion` es la base del modelo de casos: se la pasás a Nicolás C, que la integra como migración `000004`.

Tareas **prioritarias para el sábado**; como máximo, el domingo a la noche.

## Pendiente de semanas anteriores (primero)

- **Pasarle a Nicolás C** `feature/modelo-fiscalizacion` (entidades y migración de umbrales) y explicarle qué tiene.
- **Cerrar tus ramas viejas sin PR:** `feature/backoffice-admin`, `feature/datos-demo`, `feature/datos-prueba-roles`, `feature/migracion-habilitaciones` y `feature/new.guide+entities-sparano`. Lo que ya cubre `main` se descarta. **No** subir la tabla `access_audit` de `feature/migracion-habilitaciones`, porque duplica `audit_log`.
- **Usuarios demo dentro de la migración `000002`:** siguen ahí, y en Antel no deberían existir. Acordar con Nicolás H (A2) cómo evitarlos en la nube (por ejemplo, una migración nueva que los borre solo si existen y un script en `scripts/dev/` que los vuelva a crear en local). No editar la `000002`.

## Tareas

### F1 — Datos de prueba de fiscalización (sábado)
- Script en `scripts/dev/` (se puede correr más de una vez, no duplica) con:
  - un vehículo con un pesaje que supera peso + capacidad (CU-08);
  - un vehículo con la ITV vencida y actividad (CU-09);
  - un pesaje y una posición de un vehículo sin viaje en curso (CU-10);
  - nodos de tipo `SCALE` y `TRACKING` en `peripheral_node`.
- Depende del modelo de casos de Nicolás C (F0). Si no está el viernes, arrancar con los pesajes y vehículos, que no lo necesitan.
- **Terminado:** con el script, las tres detecciones generan un caso cada una.

### CU-19 — Dashboard de la autoridad (extra, domingo)
- En `backoffice/autoridades/`: cantidad de empresas y vehículos habilitados, viajes por período, volumen de carga por rubro, infracciones por tipo y tasa de confirmadas sobre detectadas.
- Exportación al menos a CSV. El PDF y los filtros por tipo de carga, ubicación y período pueden quedar para la semana 5.
- Endpoint con `@RolesAllowed(AUTHORITY)` y la validación también en el EJB.
- **Terminado:** la autoridad entra y ve los indicadores con los datos de F1; un usuario de otro rol recibe 403.

## Ramas sugeridas
`feature/datos-fiscalizacion` · `feature/dashboard-autoridad`
