-- Datos de entrada para CU-07, CU-08, CU-09, CU-10 y CU-18c (solo desarrollo).
-- Requiere las migraciones aplicadas, scripts/dev/seed-chofer-demo.sql,
-- scripts/dev/seed-nodes.sql y scripts/dev/seed-fiscalizacion-support.sql.
-- Reejecutable: conserva los mismos vehículos, viajes, rutas y eventos.
-- Los casos no se insertan a mano: ejecutá POST /api/inspection-cases/evaluate
-- con un usuario OFFICIAL, AUTHORITY o ADMINISTRATOR para que los genere el motor.
-- Usuario de autoridad demo: autoridad@demo.carga.uy / Demo1234.

begin;

do $$
begin
  if not exists (
    select 1
    from company c
    where c.registration_number = '210000000019'
  ) then
    raise exception
      'Falta la empresa demo. Ejecutá primero scripts/dev/seed-chofer-demo.sql.';
  end if;

  if not exists (
    select 1
    from app_user u
    join guide g on g.client_industry = 'Prueba de fiscalización'
      and g.origin = 'Origen demo CU-09'
      and g.destination = 'Destino demo CU-09'
    where u.email = 'fiscalizacion@demo.carga.uy'
  ) then
    raise exception
      'Faltan los prerrequisitos de fiscalización. Ejecutá scripts/dev/seed-fiscalizacion-support.sql.';
  end if;

  if not exists (
    select 1 from peripheral_node
    where id = 1 and node_type = 'SCALE'
  ) or not exists (
    select 1 from peripheral_node
    where id = 101 and node_type = 'TRACKING'
  ) then
    raise exception
      'Faltan nodos demo. Ejecutá scripts/dev/seed-nodes.sql.';
  end if;
end
$$;

-- Vehículos para pruebas funcionales de fiscalización automática:
-- FISC 0801 (CU-08): tara 12000 + capacidad 30000 = 42000 kg máx base.
-- FISC 0901 (CU-09): ITV vencida ayer; permiso vigente.
-- FISC 0902 (CU-09): permiso nacional de circulación vencido ayer; ITV vigente.
-- FISC 1001 (CU-10): vehículo sin viaje activo; registra pesaje y posición sin guía.
-- FISC 1801 (CU-18c): vehículo con viaje activo en Ruta 1 (Montevideo -> Colonia) y polilínea en trip_route.
insert into vehicle (
  company_id, license_plate, brand, model, weight, load_capacity, permit_number,
  itv_expiration_at, permit_start_at, permit_expiration_at
)
select c.id, v.license_plate, v.brand, v.model, v.weight, v.load_capacity, v.permit_number,
       v.itv_expiration_at, v.permit_start_at, v.permit_expiration_at
from company c
cross join (
  values
    ('FISC 0801', 'Scania', 'R450', 12000.00, 30000.00, 'PNC-FISC-0801',
     now() + interval '1 year', now() - interval '1 month', now() + interval '1 year'),
    ('FISC 0901', 'Mercedes-Benz', 'Actros', 9500.00, 28000.00, 'PNC-FISC-0901',
     now() - interval '1 day', now() - interval '1 month', now() + interval '1 year'),
    ('FISC 0902', 'Mercedes-Benz', 'Atego', 9000.00, 25000.00, 'PNC-FISC-0902',
     now() + interval '1 year', now() - interval '1 year', now() - interval '1 day'),
    ('FISC 1001', 'Volvo', 'FH', 9500.00, 28000.00, 'PNC-FISC-1001',
     now() + interval '1 year', now() - interval '1 month', now() + interval '1 year'),
    ('FISC 1801', 'Scania', 'G410', 11000.00, 29000.00, 'PNC-FISC-1801',
     now() + interval '1 year', now() - interval '1 month', now() + interval '1 year')
) as v(license_plate, brand, model, weight, load_capacity, permit_number, itv_expiration_at, permit_start_at, permit_expiration_at)
where c.registration_number = '210000000019'
on conflict (license_plate) do update
set weight = excluded.weight,
    load_capacity = excluded.load_capacity,
    itv_expiration_at = excluded.itv_expiration_at,
    permit_start_at = excluded.permit_start_at,
    permit_expiration_at = excluded.permit_expiration_at;

-- Guías para los viajes activos de CU-08, CU-09 y CU-18c (desvío de ruta)
insert into guide (client_industry, destination, guide_at, origin, cargo_volume)
select 'Prueba de fiscalización', 'Destino demo CU-08', now(), 'Origen demo CU-08', 20000.00
where not exists (
  select 1 from guide
  where client_industry = 'Prueba de fiscalización'
    and origin = 'Origen demo CU-08'
    and destination = 'Destino demo CU-08'
);

insert into guide (client_industry, destination, guide_at, origin, cargo_volume)
select 'Prueba de fiscalización', 'Destino demo CU-09 Permiso', now(), 'Origen demo CU-09 Permiso', 15000.00
where not exists (
  select 1 from guide
  where client_industry = 'Prueba de fiscalización'
    and origin = 'Origen demo CU-09 Permiso'
    and destination = 'Destino demo CU-09 Permiso'
);

insert into guide (
  client_industry, destination, guide_at, origin, cargo_volume,
  origin_lat, origin_lon, destination_lat, destination_lon
)
select 'Prueba de fiscalización', 'Colonia del Sacramento', now(), 'Puerto de Montevideo', 18000.00,
       -34.8833, -56.1667, -34.4626, -57.8398
where not exists (
  select 1 from guide
  where client_industry = 'Prueba de fiscalización'
    and origin = 'Puerto de Montevideo'
    and destination = 'Colonia del Sacramento'
);

-- Viaje activo para FISC 0801 (CU-08)
insert into trip (guide_id, vehicle_id, managed_by_user_id, driver_user_id)
select g.id, v.id, manager.id, driver.id
from guide g
join vehicle v on v.license_plate = 'FISC 0801'
join company c on c.id = v.company_id
join app_user manager on manager.email = 'responsable@demo.carga.uy'
join app_user driver on driver.email = 'fiscalizacion@demo.carga.uy'
where g.client_industry = 'Prueba de fiscalización'
  and g.origin = 'Origen demo CU-08'
  and g.destination = 'Destino demo CU-08'
  and not exists (select 1 from trip existing where existing.guide_id = g.id);

-- Viaje activo para FISC 0901 (CU-09 ITV vencida)
insert into trip (guide_id, vehicle_id, managed_by_user_id, driver_user_id)
select g.id, v.id, manager.id, driver.id
from guide g
join vehicle v on v.license_plate = 'FISC 0901'
join company c on c.id = v.company_id
join app_user manager on manager.email = 'responsable@demo.carga.uy'
join app_user driver on driver.email = 'fiscalizacion@demo.carga.uy'
where g.client_industry = 'Prueba de fiscalización'
  and g.origin = 'Origen demo CU-09'
  and g.destination = 'Destino demo CU-09'
  and not exists (select 1 from trip existing where existing.guide_id = g.id);

-- Viaje activo para FISC 0902 (CU-09 Permiso vencido)
insert into trip (guide_id, vehicle_id, managed_by_user_id, driver_user_id)
select g.id, v.id, manager.id, driver.id
from guide g
join vehicle v on v.license_plate = 'FISC 0902'
join company c on c.id = v.company_id
join app_user manager on manager.email = 'responsable@demo.carga.uy'
join app_user driver on driver.email = 'fiscalizacion@demo.carga.uy'
where g.client_industry = 'Prueba de fiscalización'
  and g.origin = 'Origen demo CU-09 Permiso'
  and g.destination = 'Destino demo CU-09 Permiso'
  and not exists (select 1 from trip existing where existing.guide_id = g.id);

-- Viaje activo para FISC 1801 (CU-18c Desvío de ruta Montevideo -> Colonia)
insert into trip (guide_id, vehicle_id, managed_by_user_id, driver_user_id)
select g.id, v.id, manager.id, driver.id
from guide g
join vehicle v on v.license_plate = 'FISC 1801'
join company c on c.id = v.company_id
join app_user manager on manager.email = 'responsable@demo.carga.uy'
join app_user driver on driver.email = 'fiscalizacion@demo.carga.uy'
where g.client_industry = 'Prueba de fiscalización'
  and g.origin = 'Puerto de Montevideo'
  and g.destination = 'Colonia del Sacramento'
  and not exists (select 1 from trip existing where existing.guide_id = g.id);

-- Eventos TRIP_START para que todos esos viajes estén formalmente IN_PROGRESS
insert into trip_event (trip_id, event_type, event_at)
select t.id, 'TRIP_START', now() - interval '2 hours'
from trip t
join vehicle v on v.id = t.vehicle_id
where v.license_plate in ('FISC 0801', 'FISC 0901', 'FISC 0902', 'FISC 1801')
  and not exists (
    select 1 from trip_event e
    where e.trip_id = t.id and e.event_type = 'TRIP_START'
  );

-- Polilínea OSRM precalculada para el viaje de FISC 1801 (Ruta 1: Montevideo -> Colonia)
insert into trip_route (trip_id, polyline, distance_km)
select t.id,
       '[[-34.883300,-56.166700],[-34.761100,-56.377500],[-34.675000,-56.618000],[-34.337500,-57.231400],[-34.462600,-57.839800]]',
       177.500
from trip t
join vehicle v on v.id = t.vehicle_id
where v.license_plate = 'FISC 1801'
on conflict (trip_id) do update
set polyline = excluded.polyline,
    distance_km = excluded.distance_km;

do $$
begin
  if exists (
    select 1
    from information_schema.columns
    where table_schema = current_schema()
      and table_name = 'trip'
      and column_name = 'status'
  ) then
    execute $statement$
      update trip t
      set status = 'IN_PROGRESS'
      from guide g, vehicle v
      where t.guide_id = g.id
        and t.vehicle_id = v.id
        and v.license_plate = 'FISC 0901'
        and g.client_industry = 'Prueba de fiscalización'
        and g.origin = 'Origen demo CU-09'
        and g.destination = 'Destino demo CU-09'
        and t.status <> 'IN_PROGRESS'
    $statement$;
  end if;
end
$$;

-- Refrescar eventos existentes al reejecutar para que sigan siendo recientes.
update weighing w
set recorded_at = now()
from peripheral_node n, vehicle v
where w.peripheral_node_id = n.id
  and w.vehicle_id = v.id
  and n.id = 1
  and n.node_type = 'SCALE'
  and v.license_plate = 'FISC 0801'
  and w.toll_name = 'DEMO-CU-08';

insert into weighing (peripheral_node_id, vehicle_id, license_plate, trip_id, toll_name, recorded_weight, recorded_at)
select n.id, v.id, v.license_plate, null, 'DEMO-CU-08', 50000.00, now()
from peripheral_node n
join vehicle v on v.license_plate = 'FISC 0801'
where n.id = 1
  and n.node_type = 'SCALE'
  and not exists (
    select 1 from weighing w
    where w.peripheral_node_id = n.id
      and w.vehicle_id = v.id
      and w.toll_name = 'DEMO-CU-08'
  );

update tracking_position p
set recorded_at = now(), trip_id = t.id
from peripheral_node n, vehicle v, trip t, guide g
where p.peripheral_node_id = n.id
  and p.vehicle_id = v.id
  and p.trip_id = t.id
  and t.guide_id = g.id
  and n.id = 101
  and n.node_type = 'TRACKING'
  and v.license_plate = 'FISC 0901'
  and g.origin = 'Origen demo CU-09'
  and p.latitude = -34.9011
  and p.longitude = -56.1645;

insert into tracking_position (
  peripheral_node_id, vehicle_id, trip_id, latitude, longitude, recorded_at
)
select n.id, v.id, t.id, -34.9011, -56.1645, now()
from peripheral_node n
join vehicle v on v.license_plate = 'FISC 0901'
join trip t on t.vehicle_id = v.id
join guide g on g.id = t.guide_id
where n.id = 101
  and n.node_type = 'TRACKING'
  and g.origin = 'Origen demo CU-09'
  and not exists (
    select 1 from tracking_position p
    where p.peripheral_node_id = n.id
      and p.vehicle_id = v.id
      and p.trip_id = t.id
      and p.latitude = -34.9011
      and p.longitude = -56.1645
  );

update weighing w
set recorded_at = now()
from peripheral_node n, vehicle v
where w.peripheral_node_id = n.id
  and w.vehicle_id = v.id
  and n.id = 1
  and n.node_type = 'SCALE'
  and v.license_plate = 'FISC 1001'
  and w.toll_name = 'DEMO-CU-10';

insert into weighing (peripheral_node_id, vehicle_id, license_plate, trip_id, toll_name, recorded_weight, recorded_at)
select n.id, v.id, v.license_plate, null, 'DEMO-CU-10', 9501.00, now()
from peripheral_node n
join vehicle v on v.license_plate = 'FISC 1001'
where n.id = 1
  and n.node_type = 'SCALE'
  and not exists (
    select 1 from weighing w
    where w.peripheral_node_id = n.id
      and w.vehicle_id = v.id
      and w.toll_name = 'DEMO-CU-10'
  );

update tracking_position p
set recorded_at = now(), trip_id = null
from peripheral_node n, vehicle v
where p.peripheral_node_id = n.id
  and p.vehicle_id = v.id
  and n.id = 101
  and n.node_type = 'TRACKING'
  and v.license_plate = 'FISC 1001'
  and p.latitude = -34.8833
  and p.longitude = -56.1667;

insert into tracking_position (
  peripheral_node_id, vehicle_id, trip_id, latitude, longitude, recorded_at
)
select n.id, v.id, null, -34.8833, -56.1667, now()
from peripheral_node n
join vehicle v on v.license_plate = 'FISC 1001'
where n.id = 101
  and n.node_type = 'TRACKING'
  and not exists (
    select 1 from tracking_position p
    where p.peripheral_node_id = n.id
      and p.vehicle_id = v.id
      and p.trip_id is null
      and p.latitude = -34.8833
      and p.longitude = -56.1667
  );

-- CU-09 (Permiso vencido): actividad de tracking en viaje activo de FISC 0902
insert into tracking_position (
  peripheral_node_id, vehicle_id, trip_id, latitude, longitude, recorded_at
)
select n.id, v.id, t.id, -34.8500, -56.1800, now()
from peripheral_node n
join vehicle v on v.license_plate = 'FISC 0902'
join trip t on t.vehicle_id = v.id
where n.id = 101
  and n.node_type = 'TRACKING'
  and not exists (
    select 1 from tracking_position p
    where p.peripheral_node_id = n.id
      and p.vehicle_id = v.id
      and p.latitude = -34.8500
      and p.longitude = -56.1800
  );

-- CU-18c (Desvío de ruta):
-- 1. Posición de salida en Puerto de Montevideo (-34.8833, -56.1667)
insert into tracking_position (
  peripheral_node_id, vehicle_id, trip_id, latitude, longitude, recorded_at
)
select n.id, v.id, t.id, -34.8833, -56.1667, now() - interval '35 minutes'
from peripheral_node n
join vehicle v on v.license_plate = 'FISC 1801'
join trip t on t.vehicle_id = v.id
where n.id = 101
  and n.node_type = 'TRACKING'
  and not exists (
    select 1 from tracking_position p
    where p.peripheral_node_id = n.id
      and p.vehicle_id = v.id
      and p.latitude = -34.8833
      and p.longitude = -56.1667
  );

-- 2. Posición sobre Ruta 1 en Santiago Vázquez (-34.7611, -56.3775)
insert into tracking_position (
  peripheral_node_id, vehicle_id, trip_id, latitude, longitude, recorded_at
)
select n.id, v.id, t.id, -34.7611, -56.3775, now() - interval '25 minutes'
from peripheral_node n
join vehicle v on v.license_plate = 'FISC 1801'
join trip t on t.vehicle_id = v.id
where n.id = 101
  and n.node_type = 'TRACKING'
  and not exists (
    select 1 from tracking_position p
    where p.peripheral_node_id = n.id
      and p.vehicle_id = v.id
      and p.latitude = -34.7611
      and p.longitude = -56.3775
  );

-- 3. Posición sobre la ruta en Libertad (-34.6750, -56.6180 -> distancia 0 km)
insert into tracking_position (
  peripheral_node_id, vehicle_id, trip_id, latitude, longitude, recorded_at
)
select n.id, v.id, t.id, -34.6750, -56.6180, now() - interval '10 minutes'
from peripheral_node n
join vehicle v on v.license_plate = 'FISC 1801'
join trip t on t.vehicle_id = v.id
where n.id = 101
  and n.node_type = 'TRACKING'
  and not exists (
    select 1 from tracking_position p
    where p.peripheral_node_id = n.id
      and p.vehicle_id = v.id
      and p.latitude = -34.6750
      and p.longitude = -56.6180
  );

-- 4. Posición fuera de la ruta (San José de Mayo: -34.3375, -56.7136 -> ~38 km de desvío respecto a Ruta 1)
insert into tracking_position (
  peripheral_node_id, vehicle_id, trip_id, latitude, longitude, recorded_at
)
select n.id, v.id, t.id, -34.3375, -56.7136, now()
from peripheral_node n
join vehicle v on v.license_plate = 'FISC 1801'
join trip t on t.vehicle_id = v.id
where n.id = 101
  and n.node_type = 'TRACKING'
  and not exists (
    select 1 from tracking_position p
    where p.peripheral_node_id = n.id
      and p.vehicle_id = v.id
      and p.latitude = -34.3375
      and p.longitude = -56.7136
  );

commit;

-- Resumen de las entradas disponibles para probar la detección automática.
select 'CU-08: exceso de peso' as escenario, v.license_plate, w.recorded_weight,
       null::bigint as trip_id, w.recorded_at
from weighing w
join vehicle v on v.id = w.vehicle_id
where w.toll_name = 'DEMO-CU-08'
union all
select 'CU-09: ITV vencida con actividad', v.license_plate, null::numeric,
       p.trip_id, p.recorded_at
from tracking_position p
join vehicle v on v.id = p.vehicle_id
where v.license_plate = 'FISC 0901'
  and p.latitude = -34.9011
  and p.longitude = -56.1645
union all
select 'CU-10: evento sin viaje', v.license_plate, w.recorded_weight,
       w.trip_id, w.recorded_at
from weighing w
join vehicle v on v.id = w.vehicle_id
where w.toll_name = 'DEMO-CU-10';
