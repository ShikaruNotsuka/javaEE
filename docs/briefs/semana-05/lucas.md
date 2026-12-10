# Brief S5 — Lucas — Monitoreo de viajes (CU-22) y pantalla de nodos

## Contexto

Ya hiciste el frontoffice público y la web del funcionario. Esta semana hacés dos cosas:
- **CU-22, monitoreo de viajes:** el funcionario ve los viajes en curso y terminados de todas las empresas, con sus pesajes, sus eventos, su guía y los casos de fiscalización que generaron. Lo hacés de punta a punta: API y pantalla.
- **Pantalla de nodos (N6):** en el backoffice del administrador, sobre la API de Dámaso.

## Pendiente de semanas anteriores (primero)

- **Ramas viejas:** borrar `feature/web-gestion-viajes-empresas-auditoria` y `feature/web-frontoffice-lucas` si no queda nada sin mergear.

## Tareas

### CU-22a — API de monitoreo (L · 3 pts, viernes)
- `GET /monitoring/trips?status=&companyId=&from=&to=`, solo `OFFICIAL` (validado también en el EJB):
  - primero los viajes en curso y después los terminados, del más nuevo al más viejo;
  - paginado.
- `GET /monitoring/trips/{id}` devuelve:
  - la guía (CU-03);
  - los eventos (CU-06);
  - los pesajes (CU-07);
  - la última posición;
  - los casos del viaje (CU-08 a CU-10).
- Consultas con `JOIN FETCH` o DTOs. Nada de una consulta por viaje en un bucle.
- Contrato en `docs/api/monitoreo.md`.
- **Terminado:**
  - con los datos de prueba, la lista y el detalle devuelven todo lo anterior;
  - un responsable recibe 403;
  - hay tests.

### CU-22b — Pantalla "Monitoreo de viajes" (M · 2 pts, sábado)
- Sección nueva en `frontoffice/funcionarios/`:
  - lista con estado, empresa, vehículo, origen, destino y fechas, con filtros;
  - detalle con la guía, la línea de tiempo de eventos y pesajes, y los casos con su estado.
- Los casos enlazan a la bandeja de Nicolás C (CU-23b).
- Coordinar el menú de la pantalla del funcionario con Nicolás C y Mateo.
- **Terminado:** el funcionario abre un viaje de la demo y ve su guía, sus eventos, sus pesajes y su caso.

### N6 — Pantalla de nodos en el backoffice (M · 2 pts, sábado)
- En el backoffice del administrador:
  - listado con tipo, estado y "última comunicación" (`last_seen_at`);
  - alta y modificación;
  - activar o desactivar;
  - regenerar la credencial.
- La credencial se muestra **una sola vez**, con un botón de copiar y el aviso de que no se vuelve a ver.
- Consume la API de Dámaso (N2): el contrato está el jueves y la API, el viernes. Mientras tanto, modo demo.
- **Terminado:** el administrador da de alta un nodo de tracking, copia la credencial y el mock la usa para mandar posiciones.

### Extras, si da el tiempo
- **CU-22c — viaje "sin señal":**
  - un viaje en curso se marca "sin señal" si el nodo de su vehículo no se comunica hace más de N minutos (`last_seen_at`) o si su última posición es vieja;
  - N se configura, con un valor por defecto documentado.
- La última posición en un mapa (Leaflet).

## Ramas sugeridas
`feature/cu22-monitoreo-api` · `feature/cu22-monitoreo-web` · `feature/backoffice-nodos`
