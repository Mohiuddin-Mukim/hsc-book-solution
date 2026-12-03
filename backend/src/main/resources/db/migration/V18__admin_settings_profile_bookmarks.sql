-- Phase 17: advanced admin controls, student profile and smart bookmarks.
-- Never edit previous migrations after they have been applied.
ALTER TABLE app_user ADD COLUMN IF NOT EXISTS phone VARCHAR(32);
ALTER TABLE app_user ADD COLUMN IF NOT EXISTS bio VARCHAR(500);
ALTER TABLE app_user ADD COLUMN IF NOT EXISTS avatar_url TEXT;
ALTER TABLE bookmark ADD COLUMN IF NOT EXISTS note VARCHAR(1000);
ALTER TABLE bookmark ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT now();
CREATE INDEX IF NOT EXISTS ix_bookmark_user_updated ON bookmark(user_id, updated_at DESC);

CREATE TABLE IF NOT EXISTS profile_avatar (
  user_id UUID PRIMARY KEY REFERENCES app_user(id) ON DELETE CASCADE,
  storage_key TEXT NOT NULL UNIQUE,
  mime_type VARCHAR(120) NOT NULL,
  byte_size BIGINT NOT NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS feature_flag (
  code VARCHAR(80) PRIMARY KEY,
  enabled BOOLEAN NOT NULL DEFAULT FALSE,
  description VARCHAR(300),
  updated_by UUID REFERENCES app_user(id) ON DELETE SET NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS system_setting (
  setting_key VARCHAR(100) PRIMARY KEY,
  setting_value JSONB NOT NULL DEFAULT '{}'::jsonb,
  updated_by UUID REFERENCES app_user(id) ON DELETE SET NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS api_rate_limit_config (
  scope VARCHAR(80) PRIMARY KEY,
  requests INT NOT NULL,
  window_seconds INT NOT NULL,
  enabled BOOLEAN NOT NULL DEFAULT TRUE,
  updated_by UUID REFERENCES app_user(id) ON DELETE SET NULL,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK(requests > 0), CHECK(window_seconds > 0)
);

CREATE TABLE IF NOT EXISTS system_error_log (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  correlation_id VARCHAR(100),
  http_method VARCHAR(12),
  request_path VARCHAR(500),
  status_code INT NOT NULL,
  error_message TEXT,
  actor_user_id UUID REFERENCES app_user(id) ON DELETE SET NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ix_system_error_log_created ON system_error_log(created_at DESC);

INSERT INTO feature_flag(code,enabled,description) VALUES
 ('ANDROID_BOOKMARKS_V2',true,'Enhanced bookmark list, notes and filters'),
 ('STUDENT_PROFILE_V2',true,'Premium student profile dashboard'),
 ('ADMIN_LIVE_MONITORING',true,'Live system monitoring dashboard'),
 ('MAINTENANCE_MODE',false,'Temporarily restrict non-admin traffic')
ON CONFLICT(code) DO NOTHING;

INSERT INTO system_setting(setting_key,setting_value) VALUES
 ('maintenance_message','{"message":"The system is temporarily under maintenance. Please try again shortly."}'::jsonb),
 ('maintenance_allow_admin', '{"enabled":true}'::jsonb)
ON CONFLICT(setting_key) DO NOTHING;

INSERT INTO api_rate_limit_config(scope,requests,window_seconds,enabled) VALUES
 ('API_GLOBAL',300,60,true),
 ('AUTH_PASSWORD_RESET',10,900,true)
ON CONFLICT(scope) DO NOTHING;

INSERT INTO permission(code,name) VALUES
 ('SETTINGS_READ','Read system settings'),
 ('SETTINGS_MANAGE','Manage system settings'),
 ('FEATURE_FLAG_MANAGE','Manage feature flags'),
 ('RATE_LIMIT_MANAGE','Manage API rate limits'),
 ('SYSTEM_HEALTH_READ','Read system health'),
 ('SYSTEM_MAINTENANCE','Manage maintenance mode'),
 ('AUDIT_EXPORT','Export audit history')
ON CONFLICT(code) DO NOTHING;

INSERT INTO role_permission(role_id,permission_id)
SELECT r.id,p.id FROM role r CROSS JOIN permission p
WHERE r.code='SUPER_ADMIN' ON CONFLICT DO NOTHING;
INSERT INTO role_permission(role_id,permission_id)
SELECT r.id,p.id FROM role r JOIN permission p ON p.code IN ('SETTINGS_READ','FEATURE_FLAG_MANAGE','SYSTEM_HEALTH_READ','AUDIT_READ')
WHERE r.code='ADMIN' ON CONFLICT DO NOTHING;
INSERT INTO role_permission(role_id,permission_id)
SELECT r.id,p.id FROM role r JOIN permission p ON p.code IN
('SETTINGS_READ','SETTINGS_MANAGE','FEATURE_FLAG_MANAGE','RATE_LIMIT_MANAGE','SYSTEM_HEALTH_READ','SYSTEM_MAINTENANCE','AUDIT_EXPORT')
WHERE r.code='ADMIN' ON CONFLICT DO NOTHING;
