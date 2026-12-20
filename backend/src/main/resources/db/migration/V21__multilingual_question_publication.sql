-- Phase 21: independent publication pointers per question/solution language.
-- Existing single-language pointers are retained as compatibility fallbacks.
CREATE TABLE question_language_state (
  question_id UUID NOT NULL REFERENCES question(id) ON DELETE CASCADE,
  language_code VARCHAR(10) NOT NULL,
  current_version_id UUID REFERENCES question_version(id) ON DELETE RESTRICT,
  published_version_id UUID REFERENCES question_version(id) ON DELETE RESTRICT,
  status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (question_id, language_code),
  CONSTRAINT ck_question_language_state_status CHECK (status IN ('DRAFT','SUBMITTED','CHANGES_REQUESTED','APPROVED','PUBLISHED','ARCHIVED'))
);
CREATE INDEX ix_question_language_state_published ON question_language_state(language_code, status, question_id);

INSERT INTO question_language_state(question_id, language_code, current_version_id, published_version_id, status)
SELECT latest.question_id, latest.language_code, latest.id,
       CASE WHEN pub.id IS NOT NULL THEN pub.id ELSE NULL END,
       CASE WHEN pub.id IS NOT NULL THEN 'PUBLISHED'
            WHEN latest.id = q.current_version_id AND q.status <> 'PUBLISHED' THEN q.status
            ELSE 'DRAFT' END
FROM (
  SELECT DISTINCT ON (question_id, language_code) id, question_id, language_code
  FROM question_version
  ORDER BY question_id, language_code, version_no DESC, id
) latest
JOIN question q ON q.id = latest.question_id
LEFT JOIN question_version pub ON pub.id = q.published_version_id AND pub.question_id = latest.question_id AND pub.language_code = latest.language_code
ON CONFLICT (question_id, language_code) DO NOTHING;

CREATE TABLE solution_language_state (
  solution_id UUID NOT NULL REFERENCES solution(id) ON DELETE CASCADE,
  language_code VARCHAR(10) NOT NULL,
  current_version_id UUID REFERENCES solution_version(id) ON DELETE RESTRICT,
  published_version_id UUID REFERENCES solution_version(id) ON DELETE RESTRICT,
  status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (solution_id, language_code),
  CONSTRAINT ck_solution_language_state_status CHECK (status IN ('DRAFT','SUBMITTED','CHANGES_REQUESTED','APPROVED','PUBLISHED','ARCHIVED'))
);
CREATE INDEX ix_solution_language_state_published ON solution_language_state(language_code, status, solution_id);

INSERT INTO solution_language_state(solution_id, language_code, current_version_id, published_version_id, status)
SELECT latest.solution_id, latest.language_code, latest.id,
       CASE WHEN pub.id IS NOT NULL THEN pub.id ELSE NULL END,
       CASE WHEN pub.id IS NOT NULL THEN 'PUBLISHED'
            WHEN latest.id = s.current_version_id AND s.status <> 'PUBLISHED' THEN s.status
            ELSE 'DRAFT' END
FROM (
  SELECT DISTINCT ON (solution_id, language_code) id, solution_id, language_code
  FROM solution_version
  ORDER BY solution_id, language_code, version_no DESC, id
) latest
JOIN solution s ON s.id = latest.solution_id
LEFT JOIN solution_version pub ON pub.id = s.published_version_id AND pub.solution_id = latest.solution_id AND pub.language_code = latest.language_code
ON CONFLICT (solution_id, language_code) DO NOTHING;

-- Keep every version referenced as published by its language immutable, even if
-- the legacy single published_version_id pointer later moves to another language.
CREATE OR REPLACE FUNCTION prevent_published_question_version_mutation()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF EXISTS (SELECT 1 FROM question_language_state qls
             WHERE qls.published_version_id = OLD.id)
     OR EXISTS (SELECT 1 FROM question q
                WHERE q.id = OLD.question_id AND q.status = 'PUBLISHED'
                  AND q.published_version_id = OLD.id) THEN
    RAISE EXCEPTION 'Published question version % is immutable', OLD.id USING ERRCODE='23514';
  END IF;
  RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION prevent_published_solution_version_mutation()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  IF EXISTS (SELECT 1 FROM solution_language_state sls
             WHERE sls.published_version_id = OLD.id)
     OR EXISTS (SELECT 1 FROM solution s
                WHERE s.id = OLD.solution_id AND s.status = 'PUBLISHED'
                  AND s.published_version_id = OLD.id) THEN
    RAISE EXCEPTION 'Published solution version % is immutable', OLD.id USING ERRCODE='23514';
  END IF;
  RETURN NEW;
END $$;
