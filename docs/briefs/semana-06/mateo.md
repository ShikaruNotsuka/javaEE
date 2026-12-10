# Brief S6 — Mateo — Lo atrasado (miércoles) y CU-21

## Estado al miércoles 18/11

- **Hecho:** con el #89 entregaste:
  - el seed;
  - CU-18b;
  - N9;
  - N5;
  - CU-21a y CU-21b, adelantados.
- **Pendiente:** borrar las 4 ramas viejas que quedan:
  - `feature/datos-demo`;
  - `feature/datos-prueba-roles`;
  - `feature/migracion-habilitaciones`;
  - `feature/new.guide+entities-sparano`.
- **Antes del viernes:** probar CU-21 de punta a punta con el seed nuevo y avisar en el grupo.

## Contexto

De la semana 5 no entró ninguna tarea tuya, y la entrega es el **lunes 23/11**. Esta semana hacés **solo lo atrasado y CU-21**, en este orden:

1. **Todo lo atrasado tiene que estar mergeado el miércoles 18/11:**
   - el arreglo de `seed-fiscalizacion.sql`;
   - borrar las ramas viejas;
   - CU-18b, la pantalla de parametrización;
   - N9, la clave del central ante las balanzas;
   - N5, el mock de tracking con credencial.
2. **CU-21:** la API el jueves y la pantalla el viernes. Es uno de los CU que el profesor marcó como incompletos (1/3).

El detalle de cada tarea está en `docs/briefs/semana-05/mateo.md`; acá van las fechas nuevas.

Si te trabás con algo, avisá en el grupo el mismo día. Nicolás C y Lucas ya conocen las pantallas del funcionario y la API de parametrización.

## Pendiente de semanas anteriores (primero, ⚠️ miércoles)

- **`seed-fiscalizacion.sql` sin casos a mano:**
  - que cargue solo vehículos, pesajes, posiciones y viajes, y que los casos los genere el motor (`POST /inspection-cases/evaluate`);
  - sacar los tipos que no existen (`ITV_EXPIRED_WITH_ACTIVITY`, `ACTIVITY_WITHOUT_TRIP`).
- **Ramas viejas:** borrar `feature/backoffice-admin`, `feature/datos-demo`, `feature/datos-prueba-roles`, `feature/migracion-habilitaciones` y `feature/new.guide+entities-sparano`.

## Tareas

### CU-18b — Pantalla de parametrización (S · 1 pt, ⚠️ miércoles)
- En el backoffice del administrador:
  - un slider de exceso de carga (0 a 45000 kg);
  - un slider de desvío de ruta (0 a 571 km);
  - "Confirmar" en cada uno;
  - el historial de cambios.
- La API ya está en `main`: `GET` y `PUT` de `/admin/inspection-parameters` (#84).
- **Terminado:** el administrador cambia el umbral de exceso de carga y la siguiente detección usa el valor nuevo.

### N9 — Clave del central ante las balanzas (S · 1 pt, ⚠️ miércoles)
- El central manda `Authorization: Central <clave>`, con `SCALE_CLIENT_KEY` tomada de una variable de entorno.
- `mocks/balanza.py` responde 401 si la clave no coincide.
- Avisar a Juan y a Nicolás H para que la carguen en Antel.
- **Terminado:** con la clave equivocada, el central lo registra en el log y sigue funcionando, igual que en el modo degradado.

### N5 — Mock de tracking con credencial (S · 1 pt, ⚠️ miércoles, apenas entre N3)
- `mocks/tracking.py` usa `TRACKING_NODE_CREDENTIAL` (`<id>.<secreto>`) y manda al endpoint nuevo `/nodos/tracking/posiciones`.
- `scripts/dev/seed-nodes.sql` crea los nodos de tracking de prueba con credenciales conocidas (solo desarrollo).
- Coordinar con:
  - Nicolás H, por la credencial (N3) y porque CU-15b toca el mismo archivo;
  - Dámaso (CU-15c).
- N3 de Nicolás H también vence el miércoles: dejá el mock y el seed listos antes, y conectalo apenas se mergee. Si N3 se atrasa, avisá en el grupo ese mismo día.
- **Terminado:** con `docker compose up`, el mock manda posiciones sin pegar ningún token a mano.

### CU-21a — API de fiscalización de permisos (M · 2 pts, ⚠️ jueves)
- `GET /inspection/vehicles?companyId=&sort=`, solo para `OFFICIAL`, validado también en el EJB.
- Cada vehículo trae:
  - empresa, matrícula y estado;
  - período del permiso;
  - ITV vigente o vencida;
  - cantidad de casos abiertos.
- El orden se resuelve en el JPQL.
- **Terminado:**
  - el vehículo con ITV vencida de la demo aparece marcado;
  - cada orden funciona;
  - un responsable recibe 403;
  - hay tests.

### CU-21b — Pantalla "Fiscalización" (M · 2 pts, viernes)
- Sección nueva en `frontoffice/funcionarios/`:
  - tabla agrupable por empresa y ordenable por columna;
  - vencidos resaltados;
  - enlace a los casos del vehículo en la bandeja "Infracciones".
- Usar el mismo menú que `monitoreo.html` e `infracciones.html`.
- **Terminado:** el funcionario agrupa por empresa, ordena por fin del permiso y encuentra el vehículo vencido.

## Ramas sugeridas
`fix/seed-fiscalizacion` · `feature/cu18-pantalla-backoffice` · `feature/central-clave-balanzas` · `feature/mocks-nodos-credencial` · `feature/cu21-fiscalizacion-permisos`
