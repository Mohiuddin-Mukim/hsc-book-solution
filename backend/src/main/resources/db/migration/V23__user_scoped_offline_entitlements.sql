-- Offline access expiry is user-specific. A shared manifest row allowed one student's
-- subscription end date to overwrite another student's offline expiry.
ALTER TABLE offline_manifest
    ADD COLUMN IF NOT EXISTS user_id UUID REFERENCES app_user(id) ON DELETE CASCADE;

-- Replace the legacy global version uniqueness with a per-user, per-language scope.
ALTER TABLE offline_manifest
    DROP CONSTRAINT IF EXISTS offline_manifest_scope_type_scope_id_version_no_key;

CREATE UNIQUE INDEX IF NOT EXISTS uq_offline_manifest_user_scope_language_version
    ON offline_manifest(user_id, scope_type, scope_id, language_code, version_no)
    WHERE user_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS ix_offline_manifest_user_scope
    ON offline_manifest(user_id, scope_type, scope_id, language_code, version_no DESC)
    WHERE user_id IS NOT NULL;
