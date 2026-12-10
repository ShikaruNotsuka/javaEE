-- Nodos periféricos de prueba para balanzas y tracking. SOLO desarrollo.
-- El mock (mocks/balanza.py) devuelve pesajes de los nodos 1 y 2.
-- Se puede ejecutar más de una vez: no duplica datos.
-- Credencial conocida para el GPS demo:
--   TRACKING_NODE_CREDENTIAL=101.AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8
-- Credenciales por camión (TRACKING_NODE_CREDENTIALS en .env):
--   ATP 1234=101.AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8;ABC1234=102.ICEiIyQlJicoKSorLC0uLzAxMjM0NTY3ODk6Ozw9Pj8
-- El secreto del 102 es el Base64 URL de bytes 20..3f.
-- El secreto de desarrollo es el Base64 URL de bytes 00..1f; credential_hash
-- es SHA-256 hexadecimal del texto del secreto codificado en UTF-8.
--
-- El GPS 101 queda asociado al camión ATP 1234 (GPS por camión, CU-14): es la matrícula
-- que manda el mock de tracking. Sin vehículo, todas sus posiciones darían 403.
--
-- PowerShell:
--   Get-Content scripts/dev/seed-nodes.sql | docker exec -i carga-db psql -U postgres -d postgres
-- Linux / Git Bash:
--   docker exec -i carga-db psql -U postgres -d postgres < scripts/dev/seed-nodes.sql

begin;

insert into peripheral_node (id, name, node_type, active)
values
  (1, 'Balanza Ruta 1 - Nodo 1', 'SCALE', true),
  (2, 'Balanza Ruta 5 - Nodo 2', 'SCALE', true)
on conflict (id) do nothing;

-- URL del mock de balanzas en la red de Docker (CU-07). Sin base_url, la
-- sincronización no consulta la balanza. Va solo en el nodo 1: el mock responde
-- los pesajes de todas sus balanzas en una sola URL, y con dos nodos apuntando
-- ahí se consultaría dos veces lo mismo. No pisa una URL ya configurada.
update peripheral_node
set base_url = 'http://carga-mocks:8081'
where id = 1 and (base_url is null or trim(base_url) = '');

insert into peripheral_node (
  id, name, node_type, active, credential_hash, credential_updated_at, vehicle_id
)
values (
  101, 'GPS demo fiscalización', 'TRACKING', true,
  'ea866a757e4c38babfa8127cbe9a409d3e1f93a00ff1488ff735fcf917afffd0',
  now(),
  (select id from vehicle where license_plate = 'ATP 1234')
), (
  102, 'GPS demo Ruta 5', 'TRACKING', true,
  'cf0931e168b49e987503caf18af6fe253b6b3d82a81008c3e8e1ee67c7c8dc55',
  now(),
  (select id from vehicle where license_plate = 'ABC1234')
)
on conflict (id) do update
set name = excluded.name,
    node_type = excluded.node_type,
    active = excluded.active,
    credential_hash = excluded.credential_hash,
    credential_updated_at = excluded.credential_updated_at,
    vehicle_id = excluded.vehicle_id;

-- Los ids se pusieron a mano: avanzar el contador para que el próximo nodo
-- creado sin id (por ejemplo, desde /admin/nodos) no choque con el 1 o el 2.
select setval(pg_get_serial_sequence('peripheral_node', 'id'),
              (select max(id) from peripheral_node));

commit;

-- Resultado
select id, name, node_type, active, base_url from peripheral_node order by id;