-- 006_report_media_type.sql — Support both photos (image) and videos (video) on report_images.

ALTER TABLE report_images
    ADD COLUMN IF NOT EXISTS media_type VARCHAR(16) NOT NULL DEFAULT 'image'
    CHECK (media_type IN ('image', 'video'));
