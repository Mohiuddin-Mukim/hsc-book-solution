-- Phase 22: additive bilingual display names. Existing titles remain the legacy/default value.
ALTER TABLE book ADD COLUMN IF NOT EXISTS title_en VARCHAR(240);
ALTER TABLE book ADD COLUMN IF NOT EXISTS title_bn VARCHAR(240);
ALTER TABLE chapter ADD COLUMN IF NOT EXISTS title_en VARCHAR(200);
ALTER TABLE chapter ADD COLUMN IF NOT EXISTS title_bn VARCHAR(200);
ALTER TABLE content_block ADD COLUMN IF NOT EXISTS title_en VARCHAR(240);
ALTER TABLE content_block ADD COLUMN IF NOT EXISTS title_bn VARCHAR(240);
ALTER TABLE content_item ADD COLUMN IF NOT EXISTS title_en VARCHAR(240);
ALTER TABLE content_item ADD COLUMN IF NOT EXISTS title_bn VARCHAR(240);

-- Backfill only the currently stored language-neutral title into Bangla for backward compatibility.
UPDATE book SET title_bn = COALESCE(title_bn, title), title_en = COALESCE(title_en, title);
UPDATE chapter SET title_bn = COALESCE(title_bn, title), title_en = COALESCE(title_en, title);
UPDATE content_block SET title_bn = COALESCE(title_bn, title), title_en = COALESCE(title_en, title);
UPDATE content_item SET title_bn = COALESCE(title_bn, title), title_en = COALESCE(title_en, title);
