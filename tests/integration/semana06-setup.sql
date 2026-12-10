-- Test data only for the disposable database created by scripts/test-semana06.ps1.
do $$ begin
  if current_database() <> 'monitoring_api_test' then raise exception 'Dedicated test database required'; end if;
end $$;
insert into app_user(national_id, email, password_hash, active)
select 's6-' || r.role::text, lower(r.role::text) || '@monitoring.example.invalid', u.password_hash, true
from app_role r cross join app_user u
where r.role in ('OFFICIAL','ADMINISTRATOR') and u.email = 'responsable@demo.carga.uy';
insert into app_user_role(user_id,role_id)
select u.id,r.id from app_user u join app_role r on u.email=lower(r.role::text)||'@monitoring.example.invalid';
insert into peripheral_node(name,node_type,active,base_url)
values ('Semana 06 mock','SCALE',true,'http://mock-scale:8081');
with g as (
 insert into guide(client_industry,origin,destination,guide_at,cargo_volume)
 values ('SYNC_TEST','Origen','Destino',now()-interval '2 days',10000) returning id
), t as (
 insert into trip(guide_id,vehicle_id,managed_by_user_id,driver_user_id)
 select g.id,v.id,r.id,d.id from g,vehicle v,app_user r,app_user d
 where v.license_plate='ATP 1234' and r.email='responsable@demo.carga.uy' and d.email='chofer@demo.carga.uy' returning id
) insert into trip_event(trip_id,event_type,event_at) select id,'TRIP_START',now()-interval '2 days' from t;
