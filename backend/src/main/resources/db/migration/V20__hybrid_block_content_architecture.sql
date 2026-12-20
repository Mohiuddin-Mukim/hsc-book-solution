-- Phase 20: additive hybrid block content model. Existing question/version IDs and tables remain untouched.
CREATE TABLE content_block (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  chapter_id UUID NOT NULL REFERENCES chapter(id) ON DELETE RESTRICT,
  external_id VARCHAR(160),
  block_type VARCHAR(32) NOT NULL,
  title VARCHAR(240),
  number_label VARCHAR(120),
  display_order INTEGER NOT NULL DEFAULT 0 CHECK (display_order >= 0),
  metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
  status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
  created_by UUID REFERENCES app_user(id) ON DELETE SET NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT ck_content_block_type CHECK (block_type IN ('STUDENTS_WORK','WORKED_EXAMPLE','THEORY_MCQ','EXERCISE','QUESTION_GROUP','TOPIC_GROUP','INSTRUCTION','PASSAGE','CUSTOM')),
  CONSTRAINT ck_content_block_status CHECK (status IN ('DRAFT','SUBMITTED','CHANGES_REQUESTED','APPROVED','PUBLISHED','ARCHIVED')),
  CONSTRAINT uq_content_block_external UNIQUE(chapter_id, external_id)
);
CREATE INDEX ix_content_block_chapter_order ON content_block(chapter_id, display_order, created_at);

CREATE TABLE content_item (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  block_id UUID NOT NULL REFERENCES content_block(id) ON DELETE RESTRICT,
  parent_item_id UUID REFERENCES content_item(id) ON DELETE RESTRICT,
  node_type VARCHAR(24) NOT NULL,
  external_id VARCHAR(160),
  title VARCHAR(240),
  number_label VARCHAR(120),
  display_order INTEGER NOT NULL DEFAULT 0 CHECK (display_order >= 0),
  metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
  question_id UUID REFERENCES question(id) ON DELETE RESTRICT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT ck_content_item_type CHECK (node_type IN ('GROUP','TOPIC','QUESTION','INSTRUCTION','PASSAGE','MEDIA')),
  CONSTRAINT ck_content_item_question CHECK ((node_type = 'QUESTION' AND question_id IS NOT NULL) OR (node_type <> 'QUESTION' AND question_id IS NULL)),
  CONSTRAINT uq_content_item_external UNIQUE(block_id, external_id)
);
CREATE INDEX ix_content_item_block_parent_order ON content_item(block_id, parent_item_id, display_order, created_at);
CREATE INDEX ix_content_item_question ON content_item(question_id) WHERE question_id IS NOT NULL;

-- Extensible classification is data, not a PostgreSQL enum.
CREATE TABLE question_classification (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  question_id UUID NOT NULL REFERENCES question(id) ON DELETE CASCADE,
  classification_type VARCHAR(24) NOT NULL DEFAULT 'SUBTYPE',
  code VARCHAR(80) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT ck_question_classification_type CHECK (classification_type IN ('SUBTYPE','CUSTOM','TOPIC')),
  CONSTRAINT uq_question_classification UNIQUE(question_id, classification_type, code)
);
CREATE INDEX ix_question_classification_code ON question_classification(classification_type, code);

CREATE TABLE exam_board (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  code VARCHAR(40) NOT NULL UNIQUE,
  name VARCHAR(120) NOT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE question_board_year (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  question_id UUID NOT NULL REFERENCES question(id) ON DELETE CASCADE,
  board_id UUID NOT NULL REFERENCES exam_board(id) ON DELETE RESTRICT,
  exam_year SMALLINT NOT NULL CHECK (exam_year BETWEEN 1950 AND 2150),
  exam_session VARCHAR(80),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT uq_question_board_year UNIQUE(question_id, board_id, exam_year, exam_session)
);
CREATE INDEX ix_question_board_year_question ON question_board_year(question_id);
CREATE INDEX ix_question_board_year_filter ON question_board_year(board_id, exam_year);

-- Parent/child block integrity is enforced by the service (same block, bounded depth); DB prevents cross-block parent refs.
CREATE OR REPLACE FUNCTION enforce_content_item_parent_block() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE parent_block UUID;
BEGIN
  IF NEW.parent_item_id IS NOT NULL THEN
    SELECT block_id INTO parent_block FROM content_item WHERE id = NEW.parent_item_id;
    IF parent_block IS NULL OR parent_block <> NEW.block_id THEN
      RAISE EXCEPTION 'Parent item must belong to the same content block' USING ERRCODE='23514';
    END IF;
  END IF;
  RETURN NEW;
END $$;
CREATE TRIGGER trg_content_item_parent_block BEFORE INSERT OR UPDATE OF block_id,parent_item_id ON content_item
FOR EACH ROW EXECUTE FUNCTION enforce_content_item_parent_block();

CREATE TABLE question_topic (
  question_id UUID NOT NULL REFERENCES question(id) ON DELETE CASCADE,
  topic_id UUID NOT NULL REFERENCES topic(id) ON DELETE RESTRICT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY(question_id, topic_id)
);
CREATE INDEX ix_question_topic_topic ON question_topic(topic_id, question_id);

CREATE UNIQUE INDEX uq_question_board_year_session ON question_board_year(question_id, board_id, exam_year, COALESCE(exam_session, ''));

-- Existing catalog links remain intact; cover references are additive and use the current media abstraction.
ALTER TABLE paper ADD COLUMN cover_media_asset_id UUID REFERENCES media_asset(id) ON DELETE SET NULL;
ALTER TABLE chapter ADD COLUMN cover_media_asset_id UUID REFERENCES media_asset(id) ON DELETE SET NULL;
