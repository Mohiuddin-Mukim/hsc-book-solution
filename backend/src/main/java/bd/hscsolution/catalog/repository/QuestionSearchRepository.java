package bd.hscsolution.catalog.repository;

import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.UUID;

@Repository
public interface QuestionSearchRepository extends org.springframework.data.repository.Repository<bd.hscsolution.catalog.entity.Question, UUID> {

    interface Row {
        UUID getId();
        String getExternalId();
        UUID getChapterId();
        String getChapterCode();
        String getChapterTitle();
        UUID getSubjectId();
        String getSubjectCode();
        String getSubjectName();
        UUID getPaperId();
        String getPaperCode();
        String getPaperName();
        String getLanguageCode();
        String getQuestionType();
        String getDifficulty();
        BigDecimal getMarks();
        UUID getVersionId();
        Double getRelevanceScore();
        String getNumberLabel();
        String getStemPreview();
    }

    @Query(value = """
        SELECT
          q.id AS id, q.external_id AS externalId,
          c.id AS chapterId, c.code AS chapterCode, c.title AS chapterTitle,
          s.id AS subjectId, s.code AS subjectCode, s.name AS subjectName,
          p.id AS paperId, p.code AS paperCode, p.name AS paperName,
          qv.language_code AS languageCode,
          q.question_type AS questionType, q.difficulty AS difficulty,
          qv.marks AS marks, qv.id AS versionId,
          COALESCE((SELECT ci.number_label FROM content_item ci
                    JOIN content_block cb ON cb.id=ci.block_id
                    WHERE ci.question_id=q.id AND cb.status='PUBLISHED'
                      AND nullif(btrim(ci.number_label),'') IS NOT NULL
                    ORDER BY cb.display_order, ci.display_order LIMIT 1), '') AS \"numberLabel\",
          left(coalesce(qv.stem,''), 320) AS \"stemPreview\",
          CASE
            WHEN lower(coalesce(q.external_id, '')) = lower(:query) THEN 1000.0
            WHEN cast(q.id AS text) = :query THEN 1000.0
            WHEN EXISTS(SELECT 1 FROM content_item ci JOIN content_block cb ON cb.id=ci.block_id
                        WHERE ci.question_id=q.id AND cb.status='PUBLISHED'
                          AND lower(coalesce(ci.number_label,'')) LIKE lower(concat('%',:query,'%'))) THEN 900.0
            ELSE ts_rank_cd(
              to_tsvector('simple', coalesce(qv.stem, '')),
              websearch_to_tsquery('simple', :query)
            )
          END AS relevanceScore
        FROM question q
        JOIN chapter c ON c.id = q.chapter_id
        JOIN paper p ON p.id = c.paper_id
        JOIN subject s ON s.id = p.subject_id
        JOIN question_version qv
          ON qv.id = CASE WHEN :publishedOnly THEN COALESCE(
                (SELECT coalesce(qls.published_version_id, qls.current_version_id) FROM question_language_state qls
                 JOIN question_version candidate ON candidate.id=coalesce(qls.published_version_id, qls.current_version_id)
                 WHERE qls.question_id=q.id
                   AND (:languageCode IS NULL OR qls.language_code=:languageCode)
                   AND (qls.published_version_id IS NOT NULL OR (qls.status='PUBLISHED' AND qls.current_version_id IS NOT NULL))
                 ORDER BY CASE WHEN :query <> '' AND strpos(lower(coalesce(candidate.stem,'')), lower(:query)) > 0 THEN 0 ELSE 1 END,
                          CASE WHEN qls.language_code='bn' THEN 0 WHEN qls.language_code='en' THEN 1 ELSE 2 END
                 LIMIT 1),
                (SELECT legacy.id FROM question_version legacy
                 WHERE legacy.id=q.published_version_id
                   AND (:languageCode IS NULL OR legacy.language_code=:languageCode))
             ) ELSE COALESCE(
                (SELECT qls.current_version_id FROM question_language_state qls
                 WHERE qls.question_id=q.id
                   AND (:languageCode IS NULL OR qls.language_code=:languageCode)
                   AND qls.current_version_id IS NOT NULL
                 ORDER BY CASE WHEN qls.language_code='bn' THEN 0 WHEN qls.language_code='en' THEN 1 ELSE 2 END
                 LIMIT 1),
                (SELECT legacy.id FROM question_version legacy
                 WHERE legacy.id=q.current_version_id
                   AND (:languageCode IS NULL OR legacy.language_code=:languageCode))
             ) END
        WHERE
          (:publishedOnly = false OR
             (q.status <> 'ARCHIVED' AND ((:languageCode IS NULL AND (EXISTS(SELECT 1 FROM question_language_state qls WHERE qls.question_id=q.id AND (qls.published_version_id IS NOT NULL OR (qls.status='PUBLISHED' AND qls.current_version_id IS NOT NULL))) OR (q.status='PUBLISHED' AND q.published_version_id IS NOT NULL)))
               OR (:languageCode IS NOT NULL AND (
                    EXISTS(SELECT 1 FROM question_language_state qls
                           WHERE qls.question_id=q.id AND qls.language_code=:languageCode
                             AND (qls.published_version_id IS NOT NULL OR (qls.status='PUBLISHED' AND qls.current_version_id IS NOT NULL)))
                    OR (q.status='PUBLISHED' AND EXISTS(SELECT 1 FROM question_version legacy
                           WHERE legacy.id=q.published_version_id AND legacy.language_code=:languageCode))
               )))))
          AND (:query = ''
               OR lower(coalesce(q.external_id, '')) = lower(:query)
               OR cast(q.id AS text) = :query
               OR EXISTS(SELECT 1 FROM content_item ci JOIN content_block cb ON cb.id=ci.block_id
                         WHERE ci.question_id=q.id AND cb.status='PUBLISHED'
                           AND lower(coalesce(ci.number_label,'')) LIKE lower(concat('%',:query,'%')))
               OR strpos(lower(coalesce(qv.stem,'')), lower(:query)) > 0
               OR to_tsvector('simple', coalesce(qv.stem, ''))
                    @@ websearch_to_tsquery('simple', :query))
          AND (:subjectId IS NULL OR s.id = :subjectId)
          AND (:paperId IS NULL OR p.id = :paperId)
          AND (:chapterId IS NULL OR c.id = :chapterId)
          AND (:languageCode IS NULL OR qv.language_code = :languageCode)
          AND (:questionType IS NULL OR q.question_type = :questionType)
          AND (:difficulty IS NULL OR q.difficulty = :difficulty)
        ORDER BY relevanceScore DESC, q.id ASC
        """,
        countQuery = """
        SELECT count(*)
        FROM question q
        JOIN chapter c ON c.id = q.chapter_id
        JOIN paper p ON p.id = c.paper_id
        JOIN subject s ON s.id = p.subject_id
        JOIN question_version qv
          ON qv.id = CASE WHEN :publishedOnly THEN COALESCE(
                (SELECT coalesce(qls.published_version_id, qls.current_version_id) FROM question_language_state qls
                 JOIN question_version candidate ON candidate.id=coalesce(qls.published_version_id, qls.current_version_id)
                 WHERE qls.question_id=q.id
                   AND (:languageCode IS NULL OR qls.language_code=:languageCode)
                   AND (qls.published_version_id IS NOT NULL OR (qls.status='PUBLISHED' AND qls.current_version_id IS NOT NULL))
                 ORDER BY CASE WHEN :query <> '' AND strpos(lower(coalesce(candidate.stem,'')), lower(:query)) > 0 THEN 0 ELSE 1 END,
                          CASE WHEN qls.language_code='bn' THEN 0 WHEN qls.language_code='en' THEN 1 ELSE 2 END
                 LIMIT 1),
                (SELECT legacy.id FROM question_version legacy
                 WHERE legacy.id=q.published_version_id
                   AND (:languageCode IS NULL OR legacy.language_code=:languageCode))
             ) ELSE COALESCE(
                (SELECT qls.current_version_id FROM question_language_state qls
                 WHERE qls.question_id=q.id
                   AND (:languageCode IS NULL OR qls.language_code=:languageCode)
                   AND qls.current_version_id IS NOT NULL
                 ORDER BY CASE WHEN qls.language_code='bn' THEN 0 WHEN qls.language_code='en' THEN 1 ELSE 2 END
                 LIMIT 1),
                (SELECT legacy.id FROM question_version legacy
                 WHERE legacy.id=q.current_version_id
                   AND (:languageCode IS NULL OR legacy.language_code=:languageCode))
             ) END
        WHERE
          (:publishedOnly = false OR
             (q.status <> 'ARCHIVED' AND ((:languageCode IS NULL AND (EXISTS(SELECT 1 FROM question_language_state qls WHERE qls.question_id=q.id AND (qls.published_version_id IS NOT NULL OR (qls.status='PUBLISHED' AND qls.current_version_id IS NOT NULL))) OR (q.status='PUBLISHED' AND q.published_version_id IS NOT NULL)))
               OR (:languageCode IS NOT NULL AND (
                    EXISTS(SELECT 1 FROM question_language_state qls
                           WHERE qls.question_id=q.id AND qls.language_code=:languageCode
                             AND (qls.published_version_id IS NOT NULL OR (qls.status='PUBLISHED' AND qls.current_version_id IS NOT NULL)))
                    OR (q.status='PUBLISHED' AND EXISTS(SELECT 1 FROM question_version legacy
                           WHERE legacy.id=q.published_version_id AND legacy.language_code=:languageCode))
               )))))
          AND (:query = ''
               OR lower(coalesce(q.external_id, '')) = lower(:query)
               OR cast(q.id AS text) = :query
               OR EXISTS(SELECT 1 FROM content_item ci JOIN content_block cb ON cb.id=ci.block_id
                         WHERE ci.question_id=q.id AND cb.status='PUBLISHED'
                           AND lower(coalesce(ci.number_label,'')) LIKE lower(concat('%',:query,'%')))
               OR strpos(lower(coalesce(qv.stem,'')), lower(:query)) > 0
               OR to_tsvector('simple', coalesce(qv.stem, ''))
                    @@ websearch_to_tsquery('simple', :query))
          AND (:subjectId IS NULL OR s.id = :subjectId)
          AND (:paperId IS NULL OR p.id = :paperId)
          AND (:chapterId IS NULL OR c.id = :chapterId)
          AND (:languageCode IS NULL OR qv.language_code = :languageCode)
          AND (:questionType IS NULL OR q.question_type = :questionType)
          AND (:difficulty IS NULL OR q.difficulty = :difficulty)
        """,
        nativeQuery = true)
    Page<Row> search(
            @Param("query") String query,
            @Param("publishedOnly") boolean publishedOnly,
            @Param("subjectId") UUID subjectId,
            @Param("paperId") UUID paperId,
            @Param("chapterId") UUID chapterId,
            @Param("languageCode") String languageCode,
            @Param("questionType") String questionType,
            @Param("difficulty") String difficulty,
            Pageable pageable);
}
