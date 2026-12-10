-- U1: primer administrador para desarrollo (local / Docker).
-- Usuario: admin@demo.carga.uy · Contraseña: Demo1234 (SOLO desarrollo)
-- Se puede ejecutar más de una vez: no duplica datos.
--
-- PowerShell:
--   Get-Content scripts/dev/create-admin.sql | docker exec -i carga-db psql -U postgres -d postgres
-- Linux / Git Bash:
--   docker exec -i carga-db psql -U postgres -d postgres < scripts/dev/create-admin.sql

begin;

insert into app_user (national_id, email, password_hash, active)
values (
  '00000001',
  'admin@demo.carga.uy',
  'PBKDF2WithHmacSHA512:210000:Y2FyZ2F1eS1kZW1vLXBia2RmMi1zYWx0LTMyYnl0ZXM=:K+dlzhj/+tp2SDtg/vWtJoHN88m3nw9ovt8jGQyB8xQ=',
  true
)
on conflict (email) do nothing;

insert into app_user_role (user_id, role_id)
select u.id, r.id
from app_user u
join app_role r on r.role = 'ADMINISTRATOR'
where u.email = 'admin@demo.carga.uy'
on conflict (user_id, role_id) do nothing;

commit;

-- Resultado
select u.id, u.email, u.active, array_agg(r.role) as roles
from app_user u
join app_user_role ur on ur.user_id = u.id
join app_role r on r.id = ur.role_id
where u.email = 'admin@demo.carga.uy'
group by u.id, u.email, u.active;