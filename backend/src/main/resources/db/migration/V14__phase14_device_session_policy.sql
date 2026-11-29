-- Phase 14: transparent device/session policy.
-- Never use hardware identifiers. device_key_hash is a random app-generated installation identifier.
ALTER TABLE device
    ADD COLUMN IF NOT EXISTS device_key_hash CHAR(64),
    ADD COLUMN IF NOT EXISTS last_registered_at TIMESTAMPTZ;

CREATE UNIQUE INDEX IF NOT EXISTS uq_device_user_key_hash
    ON device(user_id, device_key_hash)
    WHERE device_key_hash IS NOT NULL;

CREATE INDEX IF NOT EXISTS ix_device_user_last_seen
    ON device(user_id, status, last_seen_at DESC);

CREATE TABLE IF NOT EXISTS device_policy (
    id SMALLINT PRIMARY KEY CHECK (id = 1),
    max_active_devices INT NOT NULL DEFAULT 2 CHECK (max_active_devices BETWEEN 1 AND 10),
    user_reset_limit INT NOT NULL DEFAULT 3 CHECK (user_reset_limit BETWEEN 0 AND 20),
    reset_window_days INT NOT NULL DEFAULT 30 CHECK (reset_window_days BETWEEN 1 AND 365),
    updated_by UUID REFERENCES app_user(id) ON DELETE SET NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO device_policy(id) VALUES (1) ON CONFLICT(id) DO NOTHING;

CREATE TABLE IF NOT EXISTS device_reset_event (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    actor_user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE RESTRICT,
    device_id UUID REFERENCES device(id) ON DELETE SET NULL,
    action VARCHAR(40) NOT NULL,
    reason VARCHAR(500) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_device_reset_action CHECK (action IN ('USER_SIGN_OUT_OTHERS','ADMIN_RESET_DEVICE','ADMIN_RESET_ALL'))
);

CREATE INDEX IF NOT EXISTS ix_device_reset_user_created
    ON device_reset_event(user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS ix_device_reset_actor_created
    ON device_reset_event(actor_user_id, created_at DESC);

-- A reset revokes refresh sessions; short-lived access tokens remain valid only
-- until their normal JWT expiry (15 minutes by default).
