-- Dedicated disposable database only. Never run against the development database.
do $$
declare
  company_id bigint;
  vehicle_id bigint;
  guide_id bigint;
  trip_id bigint;
  owner_id bigint;
  driver_id bigint;
  scale_id bigint;
  gps_id bigint;
begin
  if current_database() <> 'monitoring_api_test' then
    raise exception 'These fixtures require monitoring_api_test';
  end if;
  select id into owner_id from app_user where email = 'responsable@demo.carga.uy';
  select id into driver_id from app_user where email = 'chofer@demo.carga.uy';
  insert into peripheral_node(name, node_type) values ('Monitoring scale', 'SCALE') returning id into scale_id;
  insert into peripheral_node(name, node_type) values ('Monitoring GPS', 'TRACKING') returning id into gps_id;
  for i in 1..5 loop
    if i in (1,5) then
      insert into company(trade_name, legal_name, registration_number, address, active)
        values ('Monitoring company ' || i, 'Monitoring legal ' || i, '90000000009' || i, 'Test address', i = 1)
        returning id into company_id;
    end if;
    insert into vehicle(company_id, license_plate, brand, model, weight, load_capacity, permit_number,
                        itv_expiration_at, permit_start_at, permit_expiration_at)
      values (company_id, 'MONITOR ' || i, 'Test', 'Test', 1000, 10000, 'Test permit',
              now() + interval '1 year', now() - interval '1 year', now() + interval '1 year') returning id into vehicle_id;
    insert into guide(client_industry, origin, destination, guide_at, cargo_volume)
      values ('MONITORING_TEST_' || i, 'Test origin ' || i, 'Test destination ' || i,
        case i when 1 then '2026-11-10T10:00:00-03:00'::timestamptz
               when 2 then '2026-11-12T10:00:00-03:00'::timestamptz
               when 3 then '2026-11-11T10:00:00-03:00'::timestamptz
               when 4 then '2026-11-13T02:59:59Z'::timestamptz
               else '2026-11-13T03:00:00Z'::timestamptz end, 12.5) returning id into guide_id;
    insert into trip(guide_id, vehicle_id, managed_by_user_id, driver_user_id)
      values (guide_id, vehicle_id, owner_id, driver_id) returning id into trip_id;
    if i <> 3 then
      insert into trip_event(trip_id, event_type, event_at)
        values (trip_id, 'TRIP_START', '2026-11-12T11:00:00-03:00');
    end if;
    if i = 2 then
      insert into trip_event(trip_id, event_type, event_at)
        values (trip_id, 'TRIP_END', '2026-11-12T15:00:00-03:00');
    end if;
    if i = 1 then
      insert into trip_event(trip_id, event_type, event_at, incident_description)
        values (trip_id, 'INCIDENT', '2026-11-12T11:05:00-03:00', 'Monitoring incident');
      insert into weighing(peripheral_node_id, vehicle_id, license_plate, trip_id, toll_name, recorded_weight, recorded_at)
        values (scale_id, vehicle_id, 'MONITOR 1', trip_id, 'Test toll', 50000, '2026-11-12T11:10:00-03:00'),
               (scale_id, vehicle_id, 'MONITOR 1', trip_id, 'Test toll 2', 45000, '2026-11-12T11:15:00-03:00'),
               (scale_id, vehicle_id, 'MONITOR 1', null, 'Unlinked toll', 43000, '2026-11-12T11:20:00-03:00');
      insert into tracking_position(peripheral_node_id, vehicle_id, trip_id, latitude, longitude, recorded_at)
        values (gps_id, vehicle_id, trip_id, -34.8, -56.1, '2026-11-12T11:01:00-03:00'),
               (gps_id, vehicle_id, trip_id, -34.9, -56.2, '2026-11-12T11:30:00-03:00'),
               (gps_id, vehicle_id, null, -35.0, -56.3, '2026-11-12T12:30:00-03:00');
      insert into inspection_case(vehicle_id, trip_id, case_type, status, evidence, originated_at)
        values (vehicle_id, trip_id, 'EXCESS_WEIGHT', 'DETECTED', 'Monitoring evidence', '2026-11-12T11:10:00-03:00'),
               (vehicle_id, trip_id, 'EXPIRED_ITV', 'CONFIRMED', 'Confirmed monitoring evidence', '2026-11-12T11:15:00-03:00'),
               (vehicle_id, null, 'NO_GUIDE', 'DETECTED', 'Unlinked vehicle case', '2026-11-12T11:20:00-03:00');
    end if;
  end loop;
end $$;
