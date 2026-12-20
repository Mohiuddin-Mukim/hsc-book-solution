-- Source and examination year are question-level metadata, shared by language versions.
ALTER TABLE question ADD COLUMN IF NOT EXISTS source_label VARCHAR(120);
ALTER TABLE question ADD COLUMN IF NOT EXISTS source_year SMALLINT;
ALTER TABLE question ADD CONSTRAINT ck_question_source_year CHECK (source_year IS NULL OR source_year BETWEEN 1950 AND 2150);
CREATE INDEX IF NOT EXISTS ix_question_source_year ON question(source_label, source_year);
