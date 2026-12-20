-- Offline-first analytics metadata and filterable event reporting.
ALTER TABLE analytics_event
  DROP CONSTRAINT IF EXISTS ck_analytics_event_name;

ALTER TABLE analytics_event
  ADD CONSTRAINT ck_analytics_event_name
  CHECK (event_name IN (
    'CHAPTER_READ','SEARCH_NO_RESULT','DOWNLOAD_COMPLETED','DOWNLOAD_FAILED',
    'IMPORT_OUTCOME','SUBSCRIPTION_FUNNEL','PAYMENT_OUTCOME',
    'SCREEN_VIEW','CHAPTER_VIEW','BLOCK_VIEW','QUESTION_VIEW','QUESTION_DETAIL_VIEW',
    'PRACTICE_ACTIVITY','STUDY_TIME','DOWNLOAD_ACTION','APP_STATE'
  ));

ALTER TABLE analytics_event
  ADD COLUMN IF NOT EXISTS captured_offline BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN IF NOT EXISTS client_platform VARCHAR(24) NOT NULL DEFAULT 'UNKNOWN',
  ADD COLUMN IF NOT EXISTS app_version VARCHAR(40),
  ADD COLUMN IF NOT EXISTS feature_key VARCHAR(80),
  ADD COLUMN IF NOT EXISTS screen_name VARCHAR(100),
  ADD COLUMN IF NOT EXISTS chapter_id VARCHAR(80),
  ADD COLUMN IF NOT EXISTS block_id VARCHAR(80),
  ADD COLUMN IF NOT EXISTS question_id VARCHAR(80),
  ADD COLUMN IF NOT EXISTS sync_received_at TIMESTAMPTZ NOT NULL DEFAULT now();

UPDATE analytics_event
SET captured_offline = lower(coalesce(properties->>'captureMode','')) = 'offline'
WHERE captured_offline = FALSE;

UPDATE analytics_event
SET client_platform = coalesce(properties->>'clientPlatform','UNKNOWN'),
    app_version = properties->>'appVersion',
    feature_key = properties->>'featureKey',
    screen_name = properties->>'screenName',
    chapter_id = properties->>'chapterId',
    block_id = properties->>'blockId',
    question_id = properties->>'questionId'
WHERE client_platform = 'UNKNOWN';

CREATE INDEX IF NOT EXISTS ix_analytics_event_offline_time
  ON analytics_event(captured_offline, event_time DESC);
CREATE INDEX IF NOT EXISTS ix_analytics_event_feature_time
  ON analytics_event(feature_key, event_time DESC);
CREATE INDEX IF NOT EXISTS ix_analytics_event_chapter_time
  ON analytics_event(chapter_id, event_time DESC);
CREATE INDEX IF NOT EXISTS ix_analytics_event_sync_received
  ON analytics_event(sync_received_at DESC);
