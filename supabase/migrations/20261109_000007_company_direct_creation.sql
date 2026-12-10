-- CU-20 Gestionar empresas: el funcionario puede dar de alta una empresa en forma directa,
-- sin solicitud previa (CU-11/CU-12). En ese caso la empresa no tiene application_id.
-- La restricción unique se mantiene: PostgreSQL admite varios NULL.
ALTER TABLE company ALTER COLUMN application_id DROP NOT NULL;
