-- Phase 15: privacy-conscious product analytics.
-- V2 already owns analytics_event; this migration adds idempotency indexes,
-- daily aggregates and retention metadata without replacing the raw event table.

ALTER TABLE analytics_event
  ADD COLUMN IF NOT EXISTS event_version INTEGER NOT NULL DEFAULT 1;

ALTER TABLE analytics_event
  ADD CONSTRAINT ck_analytics_event_name
  CHECK (event_name IN (
    'CHAPTER_READ',
    'SEARCH_NO_RESULT',
    'DOWNLOAD_COMPLETED',
    'DOWNLOAD_FAILED',
    'IMPORT_OUTCOME',
    'SUBSCRIPTION_FUNNEL',
    'PAYMENT_OUTCOME'
  ));

CREATE INDEX IF NOT EXISTS ix_analytics_event_time_name
  ON analytics_event(event_time DESC, event_name);
CREATE INDEX IF NOT EXISTS ix_analytics_event_user_time
  ON analytics_event(user_id, event_time DESC);
CREATE INDEX IF NOT EXISTS ix_analytics_event_name_time
  ON analytics_event(event_name, event_time DESC);

CREATE TABLE IF NOT EXISTS analytics_daily_metric (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  metric_date DATE NOT NULL,
  event_name VARCHAR(100) NOT NULL,
  dimension_key VARCHAR(40) NOT NULL DEFAULT 'TOTAL',
  dimension_value VARCHAR(160) NOT NULL DEFAULT 'ALL',
  metric_count BIGINT NOT NULL DEFAULT 0,
  metric_sum NUMERIC(20,2) NOT NULL DEFAULT 0,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE(metric_date, event_name, dimension_key, dimension_value)
);
CREATE INDEX IF NOT EXISTS ix_analytics_daily_metric_date
  ON analytics_daily_metric(metric_date DESC);
CREATE INDEX IF NOT EXISTS ix_analytics_daily_metric_event_date
  ON analytics_daily_metric(event_name, metric_date DESC);

CREATE TABLE IF NOT EXISTS analytics_retention_policy (
  id SMALLINT PRIMARY KEY CHECK (id = 1),
  raw_event_retention_days INTEGER NOT NULL DEFAULT 90 CHECK (raw_event_retention_days BETWEEN 30 AND 730),
  aggregate_retention_days INTEGER NOT NULL DEFAULT 730 CHECK (aggregate_retention_days BETWEEN 90 AND 3650),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
INSERT INTO analytics_retention_policy(id) VALUES (1) ON CONFLICT (id) DO NOTHING;
