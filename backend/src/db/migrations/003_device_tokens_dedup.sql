-- 003_device_tokens_dedup.sql — Phase 3 Step B: deduplicate FCM tokens per user/device.

ALTER TABLE device_tokens
    ADD COLUMN IF NOT EXISTS device_id VARCHAR(128);

CREATE UNIQUE INDEX IF NOT EXISTS uq_device_tokens_user_device
    ON device_tokens (user_id, device_id)
    WHERE device_id IS NOT NULL;
