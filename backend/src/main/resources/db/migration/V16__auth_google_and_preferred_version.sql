-- Authentication hardening + Google identity + explicit academic version preference.
-- V14 is reserved by the device/session-policy phase. Never edit applied migrations.

ALTER TABLE app_user RENAME COLUMN preferred_language TO preferred_version;
ALTER TABLE app_user ALTER COLUMN preferred_version TYPE VARCHAR(30);
ALTER TABLE app_user DROP CONSTRAINT IF EXISTS app_user_preferred_language_check;
ALTER TABLE app_user DROP CONSTRAINT IF EXISTS app_user_preferred_version_check;
UPDATE app_user SET preferred_version = CASE
                                            WHEN lower(preferred_version) IN ('en','english','english_version') THEN 'ENGLISH_VERSION'
                                            ELSE 'BANGLA_VERSION'
    END;
ALTER TABLE app_user ADD CONSTRAINT app_user_preferred_version_check
    CHECK (preferred_version IN ('BANGLA_VERSION','ENGLISH_VERSION'));

CREATE TABLE IF NOT EXISTS user_identity (
                                             id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    provider VARCHAR(30) NOT NULL,
    provider_subject VARCHAR(255) NOT NULL,
    email_at_link VARCHAR(320),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE(provider, provider_subject),
    UNIQUE(user_id, provider),
    CHECK(provider IN ('GOOGLE'))
    );
CREATE INDEX IF NOT EXISTS ix_user_identity_user ON user_identity(user_id);