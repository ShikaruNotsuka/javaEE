# Brief S6 — Lucas — Presentar descargo y completar CU-07

## Estado al miércoles 18/11

- **DESC-a:** entró con el #93 y se revirtió con el #94, así que hoy no está en `main`. Volvé a abrirlo como PR aparte (`feature/descargo-api`), solo con el descargo, y con `mvn test` en verde.
- **CU-07c:** el #88 y el #91 ya resolvieron casi todo:
  - la consulta programada guarda los pesajes;
  - el observador dispara la detección;
  - el pesaje se asocia al viaje en curso;
  - `POST /balanzas/sincronizar` existe;
  - los roles están corregidos.

  Queda revisarlo contra la letra, sumar los tests que falten y anotar en el PR qué se cerró.
- **DESC-b:** pendiente, después de DESC-a.

## Contexto

En el monitoreo del 16/11 el profesor pidió dejar los opcionales y terminar al 100 % los CU. Te tocan:
- **Presentar descargo del responsable,** completo (API y pantallas). Quedó en 0/3. Se engancha en CU-23, que es de Nicolás C, así que coordiná con él antes de tocar `InspectionCaseBean`.
- **Completar CU-07,** que quedó en 2/3. Nicolás C escribe los casos de prueba de CU-07 a CU-10, así que pasale lo que cierres.

## Pendiente de semanas anteriores (primero)

- Nada pendiente.

## Tareas

### DESC-a — API del descargo (L · 3 pts, ⚠️ miércoles)
La tabla `defense_statement` ya existe (un descargo por caso, con la empresa, el texto y la fecha). Falta el resto.

- **El plazo:**
  - al crear un caso, `deadline_at` = fecha de detección + `DEFENSE_PERIOD_DAYS`;
  - el plazo es un parámetro más de CU-18 (`inspection_parameter`), así el administrador lo cambia sin redesplegar;
  - el valor por defecto sale de la letra (fiscalización automática).
- **Los estados:** el caso detectado queda en `IN_RESPONSE_PERIOD`. Esto toca `InspectionCaseBean` (CU-23, de Nicolás C): avisale antes de cambiarlo. Revisar que la bandeja (`infracciones.js`), el monitoreo y el dashboard sigan contando bien.
- **Presentar:** `POST /inspection-cases/{id}/defense` con `{ "content": "..." }`, solo para `RESPONSIBLE`. El EJB valida que:
  - el vehículo del caso sea de la empresa del responsable (si no, 403);
  - el caso esté en `IN_RESPONSE_PERIOD` y dentro del plazo (si no, 409);
  - no tenga ya un descargo (si no, 409).

  Queda registrado también en `inspection_case_action`.
- **Leer:** el descargo viaja en el detalle del caso (`GET /inspection-cases/{id}`), para el funcionario y para el responsable.
- **Resolver:** si el plazo sigue abierto y no hay descargo, `confirm` responde 409.
- **Migración:** si hace falta (por ejemplo, el parámetro del plazo), es la `000010`.
- Agregar el contrato a `docs/api/`.
- **Terminado:**
  - el responsable presenta el descargo de un caso de su empresa;
  - otro responsable recibe 403;
  - fuera de plazo, o con un descargo ya presentado, recibe 409;
  - el funcionario ve el descargo en el detalle;
  - hay tests de cada camino.

### DESC-b — Pantallas del descargo (M · 2 pts, viernes, después de DESC-a)
- **Responsable**, en `frontoffice/`:
  - una bandeja con los casos de los vehículos de su empresa, con el estado y el plazo restante;
  - en cada caso en plazo, "Presentar descargo", con un texto y la confirmación;
  - después de presentarlo, el descargo y la fecha, sin poder editarlo.
- **Funcionario**, en `infracciones.html`:
  - el descargo en el detalle del caso;
  - "Confirmar" deshabilitado mientras el plazo siga abierto sin descargo.
- **Terminado:** el responsable presenta un descargo de la demo, y el funcionario lo lee y resuelve el caso.

### CU-07c — Completar CU-07 (S · 1 pt, jueves)
- Revisar CU-07 contra la letra y la especificación del CU, y cerrar lo que falte:
  - la consulta sincrónica a la balanza;
  - el modo degradado si la balanza no responde;
  - que no se dupliquen los pesajes;
  - que la pantalla muestre los pesajes consultados.
- Coordinar con Mateo, que en N9 agrega la clave del central ante las balanzas.
- Anotar en el PR qué faltaba.
- **Terminado:** cada paso del CU funciona en la demo y Nicolás C lo incluye en el documento de pruebas (FT).

## Además
- Escribir el ADR del descargo (plazo, estados y reglas) en `docs/adr/` y pasárselo a Juan.

## Ramas sugeridas
`feature/descargo-api` · `feature/descargo-pantallas` · `fix/cu07-completar`
