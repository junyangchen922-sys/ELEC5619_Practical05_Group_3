-- Optional explicit migration for environments that do not use ddl-auto=update.
ALTER TABLE activities ADD COLUMN IF NOT EXISTS photo_image bytea;
