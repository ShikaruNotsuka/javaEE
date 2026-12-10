-- CU-15: una posición por vehículo e instante, garantizado por la base.
-- El nodo reenvía una posición si no recibe respuesta (CU-15b, entrega "al menos una vez"),
-- y el MDB puede procesar el original y el reenvío en paralelo: el chequeo previo
-- (consultar y después insertar) no alcanza. Con esta restricción, el MDB inserta con
-- "on conflict do nothing" y la base resuelve la carrera.

-- 1. Los casos de fiscalización que apunten a una copia pasan a apuntar a la fila que queda
--    (la de menor id de cada vehículo e instante)
with ranked as (
    select id, min(id) over (partition by vehicle_id, recorded_at) as keep_id
    from tracking_position
)
update inspection_case ic
set tracking_position_id = r.keep_id
from ranked r
where ic.tracking_position_id = r.id
  and r.id <> r.keep_id;

-- 2. Borrar las copias
delete from tracking_position t
using tracking_position k
where t.vehicle_id = k.vehicle_id
  and t.recorded_at = k.recorded_at
  and t.id > k.id;

-- 3. La restricción. Reemplaza al índice común de la 000001, que pasa a ser redundante
create unique index if not exists uq_tracking_position_vehicle_recorded
    on tracking_position (vehicle_id, recorded_at);

drop index if exists idx_tracking_vehicle_date;