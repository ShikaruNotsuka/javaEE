-- Only for the disposable public_api_test database created by test-public-api.ps1.
do $$
declare
  owner_id bigint;
  application_id bigint;
  company_id bigint;
  vehicle_id bigint;
  guide_id bigint;
  trip_id bigint;
  first_driver_id bigint;
  registration text;
  day_start timestamptz := date_trunc('day', now() at time zone 'America/Montevideo') at time zone 'America/Montevideo';
  month_start timestamptz := date_trunc('month', now() at time zone 'America/Montevideo') at time zone 'America/Montevideo';
begin
  if current_database() <> 'public_api_test' then
    raise exception 'These fixtures require the disposable public_api_test database';
  end if;
  update company set active = false;
  for i in 1..8 loop
    registration := '90000000000' || i;
    insert into app_user(national_id, email) values ('public-test-' || i, 'public-' || i || '@example.invalid') returning id into owner_id;
    if i = 1 then first_driver_id := owner_id; end if;
    insert into company_application(trade_name, legal_name, registration_number, address, status, applicant_user_id, resolved_at)
      values ('Private company ' || i, 'Private legal name ' || i, registration, 'Private address', 'ACCEPTED', owner_id, now())
      returning id into application_id;
    insert into company(application_id, trade_name, legal_name, registration_number, address, active)
      values (application_id, 'Private company ' || i, 'Private legal name ' || i, registration, 'Private address', i <= 4)
      returning id into company_id;
    if i = 7 then continue; end if; -- No permits
    insert into vehicle(company_id, license_plate, brand, model, weight, load_capacity, permit_number,
                        itv_expiration_at, permit_start_at, permit_expiration_at)
      values (company_id, 'TEST ' || i, 'Private brand', 'Private model', 1000, 10000, 'PRIVATE-PERMIT-' || i,
              day_start + interval '1 year',
              case when i = 8 then day_start + interval '1 day' else day_start - interval '1 year' end,
              case when i = 6 then day_start - interval '1 day' else day_start + interval '1 year' end)
      returning id into vehicle_id;
    if i > 5 then continue; end if;
    -- Last month: four contributors initially. The test completes the fifth trip later.
    insert into guide(client_industry, destination, guide_at, origin, cargo_volume)
      values ('TEST-LAST', 'Private destination', month_start - interval '1 month', 'Private origin', 100)
      returning id into guide_id;
    insert into trip(guide_id, vehicle_id, managed_by_user_id, driver_user_id)
      values (guide_id, vehicle_id, owner_id, owner_id) returning id into trip_id;
    if i <= 4 then
      -- 01:00 UTC on the first of this month still belongs to the previous month in Uruguay.
      insert into trip_event(trip_id, event_type, event_at)
        values (trip_id, 'TRIP_END', month_start - interval '2 hours');
    end if;
    if i = 1 then
      -- Duplicate completion must not count the same trip twice.
      insert into trip_event(trip_id, event_type, event_at)
        values (trip_id, 'TRIP_END', month_start - interval '1 hour');
    end if;
    -- Two months ago: five companies and vehicles but only one driver, always suppressed.
    insert into guide(client_industry, destination, guide_at, origin, cargo_volume)
      values ('TEST-SINGLE-DRIVER', 'Private destination', month_start - interval '2 months', 'Private origin', 100)
      returning id into guide_id;
    insert into trip(guide_id, vehicle_id, managed_by_user_id, driver_user_id)
      values (guide_id, vehicle_id, owner_id, first_driver_id) returning id into trip_id;
    insert into trip_event(trip_id, event_type, event_at)
      values (trip_id, 'TRIP_END', month_start - interval '2 months' + interval '10 days');
  end loop;
end $$;
