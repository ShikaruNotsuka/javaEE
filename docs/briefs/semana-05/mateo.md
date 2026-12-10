# Brief S5 — Mateo — Fiscalización de permisos (CU-21), pantalla de CU-18 y mocks de nodos

## Contexto

Ya hiciste los datos de fiscalización y el dashboard de la autoridad. Esta semana tenés cuatro cosas:
- **CU-21:** el funcionario revisa los permisos y el estado de los vehículos de todas las empresas. Lo hacés de punta a punta: API y pantalla.
- **CU-18:** la pantalla del backoffice, sobre la API de Nicolás C.
- **Mock de tracking:** que use la credencial de nodo (N5).
- **Balanzas:** la clave del central (N9).

## Pendiente de semanas anteriores (primero)

- **`seed-fiscalizacion.sql` sin casos a mano:**
  - que cargue solo vehículos, pesajes, posiciones y viajes, y que los casos los genere el motor (`POST /inspection-cases/evaluate`);
  - los tipos `ITV_EXPIRED_WITH_ACTIVITY` y `ACTIVITY_WITHOUT_TRIP` no existen en el motor (allí son `EXPIRED_PERMIT` y `UNDECLARED_TRIP`). Si ya no se usan, sacarlos también de `funcionarios.js`.
- **Ramas viejas sin PR:** cerrar `feature/backoffice-admin`, `feature/datos-demo`, `feature/datos-prueba-roles`, `feature/migracion-habilitaciones` y `feature/new.guide+entities-sparano`.

## Tareas

### CU-21a — API de fiscalización de permisos (M · 2 pts, viernes)
- `GET /inspection/vehicles?companyId=&sort=`, solo para `OFFICIAL` (validado también en el EJB).
- Cada vehículo trae:
  - empresa, matrícula y estado;
  - inicio y fin del período del permiso, e ITV vigente o vencida;
  - cantidad de casos abiertos.
- Se ordena por empresa, inicio del período, fin del período, estado del vehículo o ITV vigente, con el orden resuelto en el JPQL.
- **Terminado:**
  - con los datos de prueba, el vehículo con ITV vencida aparece marcado;
  - cada orden funciona;
  - un responsable recibe 403;
  - hay tests.

### CU-21b — Pantalla "Fiscalización" (M · 2 pts, sábado)
- Sección nueva en `frontoffice/funcionarios/`:
  - tabla de vehículos que se puede agrupar por empresa (o no) y ordenar por cada columna;
  - permisos e ITV vencidos resaltados.
- Desde cada vehículo, enlace a sus casos (CU-23b de Nicolás C).
- **Terminado:** el funcionario agrupa por empresa, ordena por fin del período y encuentra el vehículo vencido de la demo.

### CU-18b — Pantalla "Parametrización de la fiscalización" (S · 1 pt, sábado)
- En el backoffice del administrador:
  - un slider de exceso de carga, de 0 a 45000 kg;
  - un slider de desvío de ruta, de 0 a 571 km;
  - en cada uno, el valor actual y el botón "Confirmar".
- Debajo, el historial de cambios: quién, cuándo, valor viejo y valor nuevo.
- Consume la API de Nicolás C (CU-18a, viernes). Mientras tanto, modo demo.
- **Terminado:** el administrador cambia el umbral y, sin redesplegar, la siguiente detección usa el valor nuevo.

### N5 — Mock de tracking con credencial de nodo (S · 1 pt, sábado)
- `mocks/tracking.py` usa `TRACKING_NODE_CREDENTIAL` (`<id>.<secreto>`) en vez de un JWT de administrador. La recibe por el compose desde `.env`.
- `scripts/dev/seed-nodes.sql` crea los nodos de prueba con credenciales conocidas, documentadas en el script (solo desarrollo).
- Coordinar con Nicolás H:
  - el formato de la credencial (N3);
  - el reintento (CU-15b), que toca el mismo archivo.
- **Terminado:** con `docker compose up`, el mock manda posiciones sin pegar ningún token a mano.

### N9 — Clave del central ante las balanzas (S · 1 pt, sábado)
- El central manda `Authorization: Central <clave>` a las balanzas, con `SCALE_CLIENT_KEY` tomada de una variable de entorno.
- `mocks/balanza.py` responde `401` si la clave no coincide.
- Avisar a Juan y Nicolás H para que carguen la variable en Antel.
- **Terminado:** con la clave equivocada, la consulta falla con `401`; el central lo registra en el log y sigue funcionando, igual que en el modo degradado.

### Extra, si da el tiempo
- **CU-19b — filtros del dashboard:** por período y por tipo de carga, aplicados también al CSV exportado.

## Ramas sugeridas
`fix/seed-fiscalizacion` · `feature/cu21-fiscalizacion-permisos` · `feature/cu18-pantalla-backoffice` · `feature/mocks-nodos-credencial`
