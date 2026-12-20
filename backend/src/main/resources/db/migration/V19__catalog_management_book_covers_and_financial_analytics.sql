-- Phase 18: non-destructive catalog management and book cover media.
ALTER TABLE book ADD COLUMN IF NOT EXISTS paper_id UUID REFERENCES paper(id) ON DELETE SET NULL;
ALTER TABLE book ADD COLUMN IF NOT EXISTS cover_media_asset_id UUID REFERENCES media_asset(id) ON DELETE SET NULL;
ALTER TABLE book ADD COLUMN IF NOT EXISTS is_active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE chapter ADD COLUMN IF NOT EXISTS is_active BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE topic ADD COLUMN IF NOT EXISTS is_active BOOLEAN NOT NULL DEFAULT TRUE;
CREATE INDEX IF NOT EXISTS ix_book_subject_active_title ON book(subject_id,is_active,title);
CREATE INDEX IF NOT EXISTS ix_book_paper_active_title ON book(paper_id,is_active,title);
CREATE INDEX IF NOT EXISTS ix_chapter_paper_active_order ON chapter(paper_id,is_active,display_order);
CREATE INDEX IF NOT EXISTS ix_topic_chapter_active_order ON topic(chapter_id,is_active,display_order);
