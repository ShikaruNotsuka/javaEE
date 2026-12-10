-- SOLO para bases desplegadas (Antel): no correr en la base local de Docker.
-- La migración 000002 crea usuarios demo con la contraseña pública Demo1234.
-- Se desactivan (no se borran, porque la empresa y el viaje demo los referencian):
-- con la cuenta inactiva, el login responde ACCOUNT_DISABLED (U3).

update app_user
set active = false
where email in ('responsable@demo.carga.uy', 'chofer@demo.carga.uy');

select email, active from app_user where email like '%@demo.carga.uy' order by email;