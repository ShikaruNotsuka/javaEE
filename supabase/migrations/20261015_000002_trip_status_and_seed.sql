-- carga.uy - D2: Estado del viaje y datos de demo (idempotente)
-- Contraseña de desarrollo para los usuarios demo: Demo1234

do $$
begin
  if not exists (select 1 from pg_type where typname = 'trip_status') then
    create type trip_status as enum (
      'ASSIGNED',
      'IN_PROGRESS',
      'FINISHED'
    );
  end if;
end $$;

alter table trip
  add column if not exists status trip_status not null default 'ASSIGNED',
  add column if not exists updated_at timestamptz not null default now(),
  add column if not exists version bigint not null default 0;

-- Usuarios demo (contraseña: Demo1234)
insert into app_user (national_id, email, password_hash, active)
values
  (
    '12345678',
    'responsable@demo.carga.uy',
    'PBKDF2WithHmacSHA512:210000:Y2FyZ2F1eS1kZW1vLXBia2RmMi1zYWx0LTMyYnl0ZXM=:K+dlzhj/+tp2SDtg/vWtJoHN88m3nw9ovt8jGQyB8xQ=',
    true
  ),
  (
    '87654321',
    'chofer@demo.carga.uy',
    'PBKDF2WithHmacSHA512:210000:Y2FyZ2F1eS1kZW1vLXBia2RmMi1zYWx0LTMyYnl0ZXM=:K+dlzhj/+tp2SDtg/vWtJoHN88m3nw9ovt8jGQyB8xQ=',
    true
  )
on conflict (email) do nothing;

-- Roles de los usuarios demo
insert into app_user_role (user_id, role_id)
select u.id, r.id
from app_user u
join app_role r on r.role = case u.email
    when 'responsable@demo.carga.uy' then 'RESPONSIBLE'::role_type
    when 'chofer@demo.carga.uy' then 'DRIVER'::role_type
  end
where u.email in ('responsable@demo.carga.uy', 'chofer@demo.carga.uy')
on conflict (user_id, role_id) do nothing;

-- Solicitud de empresa (aceptada) y empresa demo
insert into company_application (
  trade_name,
  legal_name,
  registration_number,
  address,
  status,
  applicant_user_id,
  reviewed_by_user_id,
  resolved_at
)
select
  'Transportes Demo',
  'Transportes Demo S.A.',
  '210000000019',
  'Av. Libertador 1234, Montevideo',
  'ACCEPTED',
  u.id,
  u.id,
  now()
from app_user u
where u.email = 'responsable@demo.carga.uy'
  and not exists (
    select 1 from company_application where registration_number = '210000000019'
  );

insert into company (
  application_id,
  trade_name,
  legal_name,
  registration_number,
  address
)
select
  a.id,
  a.trade_name,
  a.legal_name,
  a.registration_number,
  a.address
from company_application a
where a.registration_number = '210000000019'
on conflict (registration_number) do nothing;

-- Membresía del responsable y del chofer en la empresa demo
insert into company_membership (company_id, user_id)
select c.id, u.id
from company c, app_user u
where c.registration_number = '210000000019'
  and u.email in ('responsable@demo.carga.uy', 'chofer@demo.carga.uy')
on conflict do nothing;

-- Vehículos demo con permiso e ITV vigentes
insert into vehicle (
  company_id,
  license_plate,
  brand,
  model,
  weight,
  load_capacity,
  permit_number,
  itv_expiration_at,
  permit_start_at,
  permit_expiration_at
)
select
  c.id,
  v.license_plate,
  v.brand,
  v.model,
  v.weight,
  v.load_capacity,
  v.permit_number,
  now() + interval '1 year',
  now() - interval '1 month',
  now() + interval '11 months'
from company c
cross join (
  values
    ('ATP 1234', 'Scania', 'R450', 9500.00, 30.00, 'PNC-DEMO-0001'),
    ('ABC1234', 'Mercedes-Benz', 'Actros 2640', 12000.00, 28.00, 'PERM-001')
) as v(license_plate, brand, model, weight, load_capacity, permit_number)
where c.registration_number = '210000000019'
on conflict (license_plate) do nothing;
