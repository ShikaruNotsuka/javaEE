-- Migración 000004: Adaptar la tabla weighing existente para CU-07
-- Agrega los campos y modificaciones que la migración inicial (000001) no tenía.

-- 1. Agregar la columna license_plate si no existe
ALTER TABLE weighing ADD COLUMN IF NOT EXISTS license_plate VARCHAR(20);

-- 2. Poblar la matrícula basándose en el vehicle_id para registros históricos
UPDATE weighing w 
SET license_plate = v.license_plate
FROM vehicle v
WHERE v.id = w.vehicle_id AND w.license_plate IS NULL;

-- 3. Hacer opcional vehicle_id para permitir registrar pesajes de vehículos no ingresados en el sistema
ALTER TABLE weighing ALTER COLUMN vehicle_id DROP NOT NULL;

-- 4. Asegurar que license_plate sea obligatorio de aquí en adelante
ALTER TABLE weighing ALTER COLUMN license_plate SET NOT NULL;

-- 5. Crear índice optimizado para consultas por matrícula y fecha
CREATE INDEX IF NOT EXISTS idx_weighing_license_date ON weighing(license_plate, recorded_at);
