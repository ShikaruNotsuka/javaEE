-- Agrega base_url y credential_hash a peripheral_node para alinear con la entidad JPA
ALTER TABLE peripheral_node
ADD COLUMN IF NOT EXISTS base_url VARCHAR(255),
ADD COLUMN IF NOT EXISTS credential_hash VARCHAR(255);

-- Índice para optimizar la búsqueda de nodos por base_url
CREATE INDEX IF NOT EXISTS idx_peripheral_node_base_url ON peripheral_node(base_url);
