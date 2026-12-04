-- UC-T8 migration for existing PostgreSQL databases, including early versions of PR #51.
CREATE TABLE IF NOT EXISTS trip_cover_images (
    trip_id BIGINT PRIMARY KEY REFERENCES trips(id) ON DELETE CASCADE,
    image_data BYTEA NOT NULL,
    content_type VARCHAR(30) NOT NULL,
    CONSTRAINT chk_trip_cover_size CHECK (octet_length(image_data) <= 2097152),
    CONSTRAINT chk_trip_cover_type CHECK (content_type = 'image/jpeg')
);

-- Preserve covers previously stored directly on trips (if those columns exist).
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='trips' AND column_name='cover_image')
       AND EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='trips' AND column_name='cover_content_type') THEN
        EXECUTE 'INSERT INTO trip_cover_images (trip_id, image_data, content_type) '
             || 'SELECT id, cover_image, cover_content_type FROM trips '
             || 'WHERE cover_image IS NOT NULL AND octet_length(cover_image) > 0 '
             || 'AND cover_content_type = ''image/jpeg'' '
             || 'ON CONFLICT (trip_id) DO NOTHING';
    END IF;
END $$;

-- Remove obsolete columns only after existing covers have been copied.
ALTER TABLE trips DROP COLUMN IF EXISTS cover_image;
ALTER TABLE trips DROP COLUMN IF EXISTS cover_content_type;
