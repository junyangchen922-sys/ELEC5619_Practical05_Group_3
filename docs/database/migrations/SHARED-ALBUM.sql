-- INFRA-16 extension of the UC-T9 album table; retains existing photos.
-- Prerequisite: schema-v2.sql or UC-T9-add-trip-album.sql has created the table.
-- On a database with an existing album table, do not rerun UC-T9's CREATE TABLE.
BEGIN;
ALTER TABLE trip_album_images ADD COLUMN IF NOT EXISTS caption VARCHAR(150);
ALTER TABLE trip_album_images ADD COLUMN IF NOT EXISTS photo_date DATE;
COMMIT;
