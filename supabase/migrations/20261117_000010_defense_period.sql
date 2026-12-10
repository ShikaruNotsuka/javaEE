-- Casos anteriores que todavía no fueron resueltos: aplicar el plazo inicial de 10 días corridos.
-- Los casos nuevos obtienen el plazo vigente al detectarse; los ya fijados no se alteran.
UPDATE inspection_case
SET deadline_at = originated_at + interval '10 days', status = 'IN_RESPONSE_PERIOD'
WHERE deadline_at IS NULL AND status IN ('DETECTED', 'NOTIFIED', 'IN_RESPONSE_PERIOD');
