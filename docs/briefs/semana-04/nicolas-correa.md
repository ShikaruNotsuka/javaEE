# Brief S4 — Nicolás Correa — Fiscalización automática

## Contexto

Esta semana arranca la **fiscalización automática** (sección 3.5 de la letra): el sistema detecta posibles incumplimientos y genera **casos de fiscalización**. Te encargás del modelo de casos y de tres detecciones. CU-18 (parametrización), CU-21 (fiscalización de permisos) y CU-23 (gestión de casos), que pediste, quedan para vos en la semana 5.

Tareas **prioritarias para el sábado**; como máximo, el domingo a la noche.

## Pendiente de semanas anteriores

- **#46 (mocks), detalles menores de la revisión:** comprobar que `date=xx` responde 400, que el parámetro `unit` se respeta y que una configuración no numérica responde 400 en vez de cortar la conexión.

## Tareas

### F0 — Modelo de casos de fiscalización (⚠️ viernes)
- Las tablas base ya existen: `inspection_case` (con `inspection_case_status`: DETECTED, NOTIFIED, IN_RESPONSE_PERIOD, CONFIRMED, DISMISSED), `inspection_case_action`, `inspection_resolution` y `defense_statement`.
- Usar de base la rama de Mateo `feature/modelo-fiscalizacion`: entidades `InspectionCase`, `InspectionCaseAction`, etc., y su migración de umbrales e inmutabilidad de las acciones. Pasarla a **`000004`**, actualizada con `main`.
- Agregar lo que falta para la letra:
  - **No duplicar casos** ante el reprocesamiento: una clave única por hecho (por ejemplo, tipo de caso + pesaje o posición de origen).
  - **Acciones automáticas**: `inspection_case_action.performed_by_user_id` es obligatorio; definir un usuario de sistema o permitir que sea nulo para las detecciones.
- Avisar en el grupo cuando esté: Mateo (F1) y Dámaso lo esperan.
- **Terminado:** migración y entidades mergeadas; un caso se puede crear y consultar.

### CU-08 — Detectar exceso de carga (domingo)
- Regla: el pesaje registrado supera `vehicle.weight + vehicle.load_capacity` (más la tolerancia, si se define un umbral; hoy puede ser fija y CU-18 la vuelve configurable).
- Se dispara al guardarse un pesaje (CU-07 de Dámaso), de forma **asincrónica**, sin frenar la recepción.
- **Terminado:** un pesaje con exceso genera un caso `DETECTED` con la evidencia; reprocesarlo no genera otro.

### CU-09 — Detectar vehículo sin habilitación vigente (domingo)
- Regla: actividad (pesaje, tracking o evento del viaje) de un vehículo con el permiso (`permit_expiration_at`) o la ITV (`itv_expiration_at`) vencidos a la fecha del viaje.
- **Terminado:** actividad de un vehículo con ITV vencida genera su caso, sin duplicados.

### CU-10 — Detectar viaje sin guía (domingo)
- Regla: llega un pesaje o una posición de tracking de un vehículo que no tiene un viaje asignado y en curso.
- **Terminado:** un pesaje sin viaje genera su caso, sin duplicados.

### Para las tres
- Tests: un caso por regla, el caso que no debe disparar y el reprocesamiento sin duplicados.
- Cada creación de caso queda en `inspection_case_action` (pista de auditoría de solo agregado).

## Ramas sugeridas
`feature/modelo-casos` · `feature/detecciones-fiscalizacion`
