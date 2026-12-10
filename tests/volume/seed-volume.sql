-- Datos sintéticos para la prueba de volumen (tests/volume).
--
-- Genera "bloques" de datos con IDs fijos en rangos reservados, así la base puede crecer de a
-- poco entre niveles (bloques [from_block, to_block)) sin tocar lo que ya existe.
-- Un bloque = 20 empresas, 500 vehículos con su nodo GPS, 500 choferes y, por vehículo,
-- :trips_per_vehicle viajes, :positions_per_vehicle posiciones y :weighings_per_vehicle pesajes.
--
-- Uso (lo llama tests/volume/volume_test.py):
--   psql -v from_block=0 -v to_block=1 -v trips_per_vehicle=40 \
--        -v positions_per_vehicle=1000 -v weighings_per_vehicle=20 -f seed-volume.sql
--
-- trips_per_vehicle tiene que ser el mismo en todos los bloques de una base: el id del viaje
-- se calcula con él.
--
-- Todos los viajes tienen coordenadas y ruta en trip_route: la fiscalización (CU-18c) nunca
-- llama a IDE ni a OSRM durante la prueba. Solo para entornos descartables: los usuarios usan
-- la contraseña pública Demo1234.

\set ON_ERROR_STOP on

\if :{?from_block}
\else
  \set from_block 0
\endif
\if :{?to_block}
\else
  \set to_block 1
\endif
\if :{?trips_per_vehicle}
\else
  \set trips_per_vehicle 40
\endif
\if :{?positions_per_vehicle}
\else
  \set positions_per_vehicle 1000
\endif
\if :{?weighings_per_vehicle}
\else
  \set weighings_per_vehicle 20
\endif

set synchronous_commit = off;
set client_min_messages = warning;

begin;

-- Parámetros del bloque, para usarlos en las consultas.
create temp table vol_params on commit drop as
select :from_block::int as from_block,
       :to_block::int as to_block,
       :trips_per_vehicle::int as tpv,
       :positions_per_vehicle::int as ppv,
       :weighings_per_vehicle::int as wpv,
       'PBKDF2WithHmacSHA512:210000:Y2FyZ2F1eS1kZW1vLXBia2RmMi1zYWx0LTMyYnl0ZXM=:K+dlzhj/+tp2SDtg/vWtJoHN88m3nw9ovt8jGQyB8xQ='::text as pwd,
       -- Montevideo -> Paysandú (ruta de todos los viajes sintéticos)
       -34.9011::float8 as o_lat, -56.1645::float8 as o_lon,
       -32.3214::float8 as d_lat, -58.0756::float8 as d_lon;

-- Usuarios fijos de la prueba (una sola vez): funcionario y administrador.
insert into app_user (id, national_id, email, password_hash, active)
select 999001, '99900100', 'vol-official@volumen.test', pwd, true from vol_params
union all
select 999002, '99900200', 'vol-admin@volumen.test', pwd, true from vol_params
on conflict do nothing;

insert into app_user_role (user_id, role_id)
select u.id, r.id
from (values (999001, 'OFFICIAL'), (999002, 'ADMINISTRATOR')) as x(uid, role)
join app_user u on u.id = x.uid
join app_role r on r.role::text = x.role
on conflict do nothing;

-- Empresas: 20 por bloque
create temp table vol_company on commit drop as
select b, c, 100000 + b * 20 + c as id
from vol_params p, generate_series(p.from_block, p.to_block - 1) b, generate_series(0, 19) c;

insert into company (id, trade_name, legal_name, registration_number, address, active, created_at)
select id, 'Transporte Vol ' || id, 'Transporte Volumen ' || id || ' S.A.',
       lpad(id::text, 12, '0'), 'Ruta ' || (id % 30) || ' km ' || (id % 300), true,
       now() - interval '3 years'
from vol_company;

-- Responsables: uno por empresa
insert into app_user (id, national_id, email, password_hash, active, created_at)
select 1000000 + b * 20 + c, (10000000 + b * 20 + c)::text,
       'vol-resp-' || (1000000 + b * 20 + c) || '@volumen.test', p.pwd, true, now() - interval '3 years'
from vol_company, vol_params p;

-- Vehículos, choferes y nodos GPS: 500 por bloque (25 por empresa)
create temp table vol_vehicle on commit drop as
select b, v, 1000000 + b * 500 + v as id, 100000 + b * 20 + v / 25 as company_id,
       2000000 + b * 500 + v as driver_id, 1000000 + b * 20 + v / 25 as responsible_id
from vol_params p, generate_series(p.from_block, p.to_block - 1) b, generate_series(0, 499) v;

insert into app_user (id, national_id, email, password_hash, active, created_at)
select driver_id, (20000000 + b * 500 + v)::text, 'vol-driver-' || driver_id || '@volumen.test',
       p.pwd, true, now() - interval '3 years'
from vol_vehicle, vol_params p;

insert into app_user_role (user_id, role_id)
select u.uid, r.id
from (select responsible_id as uid, 'RESPONSIBLE' as role from vol_vehicle group by responsible_id
      union all
      select driver_id, 'DRIVER' from vol_vehicle) u
join app_role r on r.role::text = u.role;

insert into company_membership (company_id, user_id)
select company_id, responsible_id from vol_vehicle group by company_id, responsible_id
union all
select company_id, driver_id from vol_vehicle;

insert into vehicle (id, company_id, license_plate, brand, model, weight, load_capacity, permit_number,
                     itv_expiration_at, permit_start_at, permit_expiration_at)
select id, company_id, 'VOL' || id, 'Volvo', 'FH ' || (400 + v % 100), 12000, 30000,
       'PERM-' || id, now() + interval '2 years', now() - interval '3 years', now() + interval '2 years'
from vol_vehicle;

-- Nodo GPS por camión: credencial "<id>.vol-secret-<id>" (solo se guarda el SHA-256 del secreto)
insert into peripheral_node (id, name, node_type, active, credential_hash, credential_updated_at,
                             vehicle_id, created_at)
select id, 'GPS volumen ' || id, 'TRACKING', true,
       encode(sha256(convert_to('vol-secret-' || id, 'UTF8')), 'hex'), now(), id, now()
from vol_vehicle;

-- Balanzas: 10 por bloque, sin base_url (el pedido programado de pesajes las saltea)
insert into peripheral_node (id, name, node_type, active, created_at)
select 900000 + b * 10 + s, 'Balanza volumen ' || (900000 + b * 10 + s), 'SCALE', true, now()
from vol_params p, generate_series(p.from_block, p.to_block - 1) b, generate_series(0, 9) s;

-- Guías y viajes: tpv por vehículo; el último está en curso, los demás terminados
create temp table vol_trip on commit drop as
select vv.*, k, 10000000::bigint + (vv.b * 500 + vv.v)::bigint * p.tpv + k as trip_id,
       (k = p.tpv - 1) as active,
       now() - ((p.tpv - k) * interval '18 hours') as started_at
from vol_vehicle vv, vol_params p, generate_series(0, p.tpv - 1) k;

insert into guide (id, client_industry, origin, destination, guide_at, cargo_volume,
                   origin_lat, origin_lon, destination_lat, destination_lon)
select trip_id, 'Industria ' || (trip_id % 50), 'Montevideo', 'Paysandú', started_at,
       10 + (trip_id % 20), p.o_lat, p.o_lon, p.d_lat, p.d_lon
from vol_trip, vol_params p;

insert into trip (id, guide_id, vehicle_id, managed_by_user_id, driver_user_id, status, updated_at)
select trip_id, trip_id, id, responsible_id, driver_id,
       (case when active then 'IN_PROGRESS' else 'FINISHED' end)::trip_status, started_at
from vol_trip;

-- Ruta ya calculada: 11 puntos [lon, lat] en línea recta, como guarda OSRM
insert into trip_route (trip_id, polyline, distance_km, created_at)
select t.trip_id, r.polyline, 330.000, t.started_at
from vol_trip t,
     (select '[' || string_agg('[' || round((p.o_lon + (p.d_lon - p.o_lon) * i / 10.0)::numeric, 5) || ','
                                     || round((p.o_lat + (p.d_lat - p.o_lat) * i / 10.0)::numeric, 5) || ']', ',' order by i)
             || ']' as polyline
      from vol_params p, generate_series(0, 10) i) r;

-- Eventos: inicio, incidente y fin en los terminados; solo inicio en el viaje en curso
insert into trip_event (trip_id, event_volume, event_type, event_at, incident_description)
select trip_id, null::numeric, 'TRIP_START'::trip_event_type, started_at, null::text from vol_trip
union all
select trip_id, null, 'INCIDENT', started_at + interval '4 hours', 'Demora en peaje (volumen)'
from vol_trip where not active
union all
select trip_id, null, 'TRIP_END', started_at + interval '9 hours', null from vol_trip where not active;

-- Casos de fiscalización: uno cada 10 viajes terminados, con tipos y estados variados
insert into inspection_case (vehicle_id, trip_id, case_type, status, evidence, originated_at, deadline_at, dedup_key)
select id, trip_id,
       (array['OVERWEIGHT', 'EXPIRED_PERMIT', 'UNDECLARED_TRIP', 'ROUTE_DEVIATION'])[1 + (trip_id % 4)::int],
       st::inspection_case_status,
       'Caso sintético de la prueba de volumen para el viaje #' || trip_id,
       started_at + interval '5 hours',
       case when st = 'IN_RESPONSE_PERIOD' then started_at + interval '10 days' end,
       'VOL:TRIP:' || trip_id
from (select t.*, (array['DETECTED', 'IN_RESPONSE_PERIOD', 'CONFIRMED', 'DISMISSED'])[1 + ((trip_id / 10) % 4)::int] as st
      from vol_trip t where not active and trip_id % 10 = 0) x;

-- Posiciones GPS: ppv por vehículo, una por minuto hacia atrás, sobre la ruta
insert into tracking_position (peripheral_node_id, vehicle_id, trip_id, latitude, longitude, recorded_at)
select vv.id, vv.id, null,
       p.o_lat + (p.d_lat - p.o_lat) * ((n % 600) / 600.0),
       p.o_lon + (p.d_lon - p.o_lon) * ((n % 600) / 600.0),
       date_trunc('minute', now()) - interval '1 day' - n * interval '1 minute'
from vol_vehicle vv, vol_params p, generate_series(1, p.ppv) n;

-- Pesajes: wpv por vehículo, repartidos entre las balanzas del bloque
insert into weighing (peripheral_node_id, vehicle_id, trip_id, toll_name, recorded_weight, recorded_at, license_plate)
select 900000 + vv.b * 10 + (n % 10), vv.id, null, 'Peaje volumen ' || (n % 10),
       25000 + ((vv.id + n) % 15000), now() - interval '1 day' - n * interval '6 hours', 'VOL' || vv.id
from vol_vehicle vv, vol_params p, generate_series(1, p.wpv) n;

-- Bitácora: 10 registros por vehículo
insert into audit_log (action, entity_type, entity_id, performed_by, performed_at, details)
select 'VOLUME_SEED', 'VEHICLE', vv.id, 'vol-admin@volumen.test', now() - n * interval '1 hour',
       'Registro sintético ' || n
from vol_vehicle vv, generate_series(1, 10) n;

-- Las identidades siguen después de los IDs fijos
select setval(pg_get_serial_sequence('company', 'id'), greatest((select max(id) from company), 1));
select setval(pg_get_serial_sequence('app_user', 'id'), greatest((select max(id) from app_user), 1));
select setval(pg_get_serial_sequence('vehicle', 'id'), greatest((select max(id) from vehicle), 1));
select setval(pg_get_serial_sequence('peripheral_node', 'id'), greatest((select max(id) from peripheral_node), 1));
select setval(pg_get_serial_sequence('guide', 'id'), greatest((select max(id) from guide), 1));
select setval(pg_get_serial_sequence('trip', 'id'), greatest((select max(id) from trip), 1));

commit;
