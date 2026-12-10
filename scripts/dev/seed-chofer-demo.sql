-- Datos de prueba para la web de empresa y la app del chofer (local / Docker).
-- Contraseña de desarrollo para ambos usuarios: Demo1234
-- Se puede ejecutar más de una vez: no duplica datos.

begin;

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

-- Roles
insert into app_user_role (user_id, role_id)
select u.id, r.id
from app_user u
join app_role r on r.role = case u.email
    when 'responsable@demo.carga.uy' then 'RESPONSIBLE'::role_type
    when 'chofer@demo.carga.uy' then 'DRIVER'::role_type
  end
where u.email in ('responsable@demo.carga.uy', 'chofer@demo.carga.uy')
on conflict (user_id, role_id) do nothing;

-- Solicitud de empresa (aceptada) y empresa
insert into company_application (trade_name, legal_name, registration_number, address, status,
                                 applicant_user_id, reviewed_by_user_id, resolved_at)
select 'Transportes Demo', 'Transportes Demo S.A.', '210000000019', 'Av. Libertador 1234, Montevideo',
       'ACCEPTED', u.id, u.id, now()
from app_user u
where u.email = 'responsable@demo.carga.uy'
  and not exists (select 1 from company_application where registration_number = '210000000019');

insert into company (application_id, trade_name, legal_name, registration_number, address)
select a.id, a.trade_name, a.legal_name, a.registration_number, a.address
from company_application a
where a.registration_number = '210000000019'
on conflict (registration_number) do nothing;

-- Responsable y chofer pertenecen a la empresa
insert into company_membership (company_id, user_id)
select c.id, u.id
from company c, app_user u
where c.registration_number = '210000000019'
  and u.email in ('responsable@demo.carga.uy', 'chofer@demo.carga.uy')
on conflict do nothing;

-- Vehículo con permiso e ITV vigentes
insert into vehicle (company_id, license_plate, brand, model, weight, load_capacity, permit_number,
                     itv_expiration_at, permit_start_at, permit_expiration_at)
select c.id, 'ATP 1234', 'Scania', 'R450', 9500.00, 30.00, 'PNC-DEMO-0001',
       now() + interval '1 year', now() - interval '1 month', now() + interval '1 year'
from company c
where c.registration_number = '210000000019'
on conflict (license_plate) do nothing;

-- Segundo camión, el del GPS 102 del mock de tracking (Ruta 5)
insert into vehicle (company_id, license_plate, brand, model, weight, load_capacity, permit_number,
                     itv_expiration_at, permit_start_at, permit_expiration_at)
select c.id, 'ABC1234', 'Mercedes-Benz', 'Actros 2640', 9800.00, 30.00, 'PNC-DEMO-0002',
       now() + interval '1 year', now() - interval '1 month', now() + interval '1 year'
from company c
where c.registration_number = '210000000019'
on conflict (license_plate) do nothing;

-- Guía y viaje asignado al chofer (solo si el chofer todavía no tiene viaje)
with new_guide as (
  insert into guide (client_industry, destination, guide_at, origin, cargo_volume)
  select 'Forestal / Celulosa', 'Planta Durazno - Ruta 5 Km 183', now() + interval '1 day',
         'Puerto de Montevideo', 20.00
  where not exists (
    select 1 from trip t join app_user d on d.id = t.driver_user_id
    where d.email = 'chofer@demo.carga.uy'
  )
  returning id
)
insert into trip (guide_id, vehicle_id, managed_by_user_id, driver_user_id)
select g.id, v.id, r.id, d.id
from new_guide g,
     vehicle v,
     app_user r,
     app_user d
where v.license_plate = 'ATP 1234'
  and r.email = 'responsable@demo.carga.uy'
  and d.email = 'chofer@demo.carga.uy';

commit;

-- Resultado
select t.id as trip_id, g.origin, g.destination, g.cargo_volume, v.license_plate, v.load_capacity, d.email as chofer
from trip t
join guide g on g.id = t.guide_id
join vehicle v on v.id = t.vehicle_id
join app_user d on d.id = t.driver_user_id;
