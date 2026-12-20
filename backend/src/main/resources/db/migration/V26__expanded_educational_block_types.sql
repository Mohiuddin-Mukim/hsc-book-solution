-- Add subject-neutral block categories used by textbook/exam structures.
ALTER TABLE content_block DROP CONSTRAINT IF EXISTS ck_content_block_type;
ALTER TABLE content_block ADD CONSTRAINT ck_content_block_type CHECK (
  block_type IN (
    'STUDENTS_WORK','WORKED_EXAMPLE','EXAMPLE','THEORY_MCQ','MCQ','CQ',
    'SHORT_QUESTION','EXERCISE','QUESTION_GROUP','TOPIC_GROUP',
    'INSTRUCTION','PASSAGE','CUSTOM'
  )
);
