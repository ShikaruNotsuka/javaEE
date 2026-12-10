# Brief S5 — Nicolás C — Gestión de casos y parametrización de la fiscalización

## Contexto

Con las detecciones de la semana 4, el sistema ya genera casos. Esta semana cerrás la fiscalización con los dos CU que pediste:
- **CU-23:** el funcionario trabaja los casos desde su bandeja. Los confirma o desestima, con evidencia y resolución.
- **CU-18:** el administrador cambia los umbrales sin redesplegar.

Lucas (CU-22) y Mateo (pantalla de CU-18) usan tus APIs, así que **los endpoints van el viernes**.

## Pendiente de semanas anteriores (primero)

- **Menores de la revisión del #56:**
  - `docs/ENDPOINTS.md`: `/evaluate` acepta también `ADMINISTRATOR` y devuelve una lista de casos.
  - CU-09 toma como referencia la fecha de la actividad, no la de la guía (`resolveReferenceTime`).
- **#46 (mocks):**
  - `date=xx` responde 400;
  - el parámetro `unit` se respeta;
  - una configuración no numérica responde 400.

## Tareas

### CU-23a — API de gestión de casos (L · 3 pts, ⚠️ viernes)
- `POST /inspection-cases/{id}/confirm` y `POST /inspection-cases/{id}/dismiss`:
  - reciben `{ "reason" }`, opcional, de hasta 1000 caracteres;
  - solo `OFFICIAL`, validado también en el EJB.
- Al resolver:
  - el caso pasa a `CONFIRMED` o `DISMISSED`;
  - se guarda `inspection_resolution` (funcionario, motivo y fecha);
  - se agrega la acción en `inspection_case_action`.
- Si dos funcionarios resuelven el mismo caso a la vez, el segundo recibe 409 `CASE_ALREADY_RESOLVED`.
- El detalle (`GET /inspection-cases/{id}`) devuelve:
  - la evidencia: el pesaje, la posición o el evento de origen, con el vehículo, la empresa y el viaje;
  - la resolución, si la hay.
- Filtrar en el JPQL, no en Java: hoy `listCases` trae todo a memoria, y la bandeja tiene que andar con muchos casos.
- **Terminado:**
  - confirmar y desestimar quedan registrados con el nombre del funcionario, el caso, la fecha y la resolución;
  - resolver dos veces da 409;
  - hay tests de cada camino.

### CU-23b — Bandeja "Infracciones" del funcionario (M · 2 pts, sábado)
- Sección nueva en `frontoffice/funcionarios/` con:
  - un listado por fecha, con filtro por estado y tipo;
  - el detalle con la evidencia;
  - los botones "Confirmar infracción" y "Desestimar caso", con un campo de motivo (contador hasta 1000).
- Coordinar el menú con Lucas (CU-22) y Mateo (CU-21), que suman secciones en la misma pantalla.
- **Terminado:** el funcionario confirma un caso de la demo, vuelve a la bandeja y lo ve resuelto.

### CU-18a — API de parametrización (M · 2 pts, ⚠️ viernes)
- `GET /admin/inspection-parameters` y `PUT /admin/inspection-parameters/{key}`, solo `ADMINISTRATOR`. Rangos:
  - exceso de carga: entre 0 y 45000 kg;
  - desvío de ruta: entre 0 y 571 km.
- Usa `inspection_parameter`, que ya guarda el historial (`valid_from` y `valid_until`):
  - un cambio cierra el valor vigente y abre uno nuevo, sin editar filas viejas;
  - queda en `audit_log` con el usuario, el valor viejo y el nuevo.
- CU-08 lee el umbral vigente al evaluar cada pesaje, sin redesplegar.
- **Terminado:**
  - con un umbral más bajo, un pesaje que antes no generaba caso ahora lo genera;
  - un valor fuera de rango da 400.

## Ramas sugeridas
`feature/cu23-gestion-casos` · `feature/cu18-parametrizacion`
