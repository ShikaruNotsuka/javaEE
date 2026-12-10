-- Prerrequisitos de soporte para scripts/dev/seed-fiscalizacion.sql.
-- Requiere scripts/dev/seed-chofer-demo.sql y las migraciones aplicadas.
-- Solo para desarrollo; se puede ejecutar más de una vez.

begin;

do $$
begin
  if not exists (
    select 1
    from company c
    join app_user u on u.email = 'responsable@demo.carga.uy'
    where c.registration_number = '210000000019'
  ) then
    raise exception
      'Falta la empresa o el responsable demo. Ejecutá primero scripts/dev/seed-chofer-demo.sql.';
  end if;
end
$$;

insert into app_user (national_id, email, password_hash, active)
values ('90000009', 'fiscalizacion@demo.carga.uy', null, true)
on conflict (email) do nothing;

insert into app_user (national_id, email, password_hash, active)
values (
  '90000019',
  'autoridad@demo.carga.uy',
  'PBKDF2WithHmacSHA512:210000:Y2FyZ2F1eS1kZW1vLXBia2RmMi1zYWx0LTMyYnl0ZXM=:K+dlzhj/+tp2SDtg/vWtJoHN88m3nw9ovt8jGQyB8xQ=',
  true
)
on conflict (email) do nothing;

insert into app_user_role (user_id, role_id)
select u.id, r.id
from app_user u
join app_role r on r.role = 'DRIVER'
where u.email = 'fiscalizacion@demo.carga.uy'
on conflict (user_id, role_id) do nothing;

insert into app_user_role (user_id, role_id)
select u.id, r.id
from app_user u
join app_role r on r.role = 'AUTHORITY'
where u.email = 'autoridad@demo.carga.uy'
on conflict (user_id, role_id) do nothing;

insert into app_user (national_id, email, password_hash, active)
values (
  '90000029',
  'funcionario@demo.carga.uy',
  'PBKDF2WithHmacSHA512:210000:Y2FyZ2F1eS1kZW1vLXBia2RmMi1zYWx0LTMyYnl0ZXM=:K+dlzhj/+tp2SDtg/vWtJoHN88m3nw9ovt8jGQyB8xQ=',
  true
)
on conflict (email) do nothing;

insert into app_user_role (user_id, role_id)
select u.id, r.id
from app_user u
join app_role r on r.role = 'OFFICIAL'
where u.email = 'funcionario@demo.carga.uy'
on conflict (user_id, role_id) do nothing;

insert into company_membership (company_id, user_id)
select c.id, u.id
from company c
join app_user u on u.email = 'fiscalizacion@demo.carga.uy'
where c.registration_number = '210000000019'
on conflict do nothing;

insert into guide (client_industry, destination, guide_at, origin, cargo_volume)
select 'Prueba de fiscalización', 'Destino demo CU-09', now(), 'Origen demo CU-09', 10.00
where not exists (
  select 1 from guide
  where client_industry = 'Prueba de fiscalización'
    and origin = 'Origen demo CU-09'
    and destination = 'Destino demo CU-09'
);

commit;
