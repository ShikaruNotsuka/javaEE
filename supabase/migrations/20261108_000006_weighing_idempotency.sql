-- Migración 000006: restricción de idempotencia de los pesajes (CU-07).
-- Los nodos de prueba que usa el mock están en scripts/dev/seed-nodes.sql (solo desarrollo).

ALTER TABLE weighing DROP CONSTRAINT IF EXISTS uk_weighing_idempotency;
ALTER TABLE weighing ADD CONSTRAINT uk_weighing_idempotency
    UNIQUE (license_plate, peripheral_node_id, recorded_at);