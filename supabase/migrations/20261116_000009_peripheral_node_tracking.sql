-- N1 (CU-13 / CU-14): completa peripheral_node según docs/decision-nodos.md, sección 4.
-- base_url y credential_hash ya los agregó la 000008.
-- GPS por camión: cada nodo TRACKING es el dispositivo de un vehículo concreto.

alter table peripheral_node
  add column if not exists credential_updated_at timestamptz,
  add column if not exists last_seen_at timestamptz,
  add column if not exists created_at timestamptz not null default now(),
  add column if not exists vehicle_id bigint references vehicle(id);

-- Solo un nodo de rastreo puede estar asociado a un vehículo
alter table peripheral_node
  add constraint ck_peripheral_node_vehicle_only_tracking
  check (vehicle_id is null or node_type = 'TRACKING');

create unique index if not exists uq_peripheral_node_name on peripheral_node (name);
create index if not exists idx_peripheral_node_vehicle on peripheral_node (vehicle_id);