-- Additive migration: existing labels and activities remain unchanged.
BEGIN;
ALTER TABLE trips ADD COLUMN IF NOT EXISTS destination_city VARCHAR(100);
ALTER TABLE trips ADD COLUMN IF NOT EXISTS destination_region VARCHAR(120);
ALTER TABLE trips ADD COLUMN IF NOT EXISTS destination_country_code VARCHAR(2);
ALTER TABLE trips ADD COLUMN IF NOT EXISTS destination_latitude DOUBLE PRECISION;
ALTER TABLE trips ADD COLUMN IF NOT EXISTS destination_longitude DOUBLE PRECISION;
ALTER TABLE trips ADD COLUMN IF NOT EXISTS destination_provider_id BIGINT;
COMMIT;
