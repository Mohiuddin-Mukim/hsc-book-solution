-- Unified web + mobile analytics, session duration and engagement metadata.
ALTER TABLE analytics_event
  ADD COLUMN IF NOT EXISTS session_id VARCHAR(80),
  ADD COLUMN IF NOT EXISTS session_duration_ms BIGINT,
  ADD COLUMN IF NOT EXISTS active_duration_ms BIGINT;

ALTER TABLE analytics_event DROP CONSTRAINT IF EXISTS ck_analytics_event_name;
ALTER TABLE analytics_event ADD CONSTRAINT ck_analytics_event_name CHECK (event_name IN (
  'CHAPTER_READ','SEARCH_NO_RESULT','DOWNLOAD_COMPLETED','DOWNLOAD_FAILED',
  'IMPORT_OUTCOME','SUBSCRIPTION_FUNNEL','PAYMENT_OUTCOME','SCREEN_VIEW',
  'CHAPTER_VIEW','BLOCK_VIEW','QUESTION_VIEW','QUESTION_DETAIL_VIEW',
  'PRACTICE_ACTIVITY','STUDY_TIME','DOWNLOAD_ACTION','APP_STATE',
  'SESSION_START','SESSION_END','WEB_INTERACTION'
));

ALTER TABLE analytics_event DROP CONSTRAINT IF EXISTS ck_analytics_event_session_duration;
ALTER TABLE analytics_event ADD CONSTRAINT ck_analytics_event_session_duration
  CHECK ((session_duration_ms IS NULL OR session_duration_ms BETWEEN 0 AND 86400000)
     AND (active_duration_ms IS NULL OR active_duration_ms BETWEEN 0 AND 86400000));

CREATE INDEX IF NOT EXISTS ix_analytics_event_platform_time
  ON analytics_event(client_platform,event_time DESC);
CREATE INDEX IF NOT EXISTS ix_analytics_event_session
  ON analytics_event(session_id,event_time DESC) WHERE session_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS ix_analytics_event_session_end
  ON analytics_event(event_name,client_platform,event_time DESC) WHERE event_name='SESSION_END';
