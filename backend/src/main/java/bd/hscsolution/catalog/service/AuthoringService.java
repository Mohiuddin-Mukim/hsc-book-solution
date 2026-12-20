package bd.hscsolution.catalog.service;

import bd.hscsolution.catalog.dto.*;
import bd.hscsolution.catalog.entity.*;
import bd.hscsolution.catalog.entity.AcademicEnums.ContentStatus;
import bd.hscsolution.catalog.repository.*;
import bd.hscsolution.media.*;
import bd.hscsolution.security.AuditService;
import jakarta.transaction.Transactional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.*;

@Service
public class AuthoringService {
    private final QuestionRepository questions;
    private final QuestionVersionRepository qVersions;
    private final SolutionRepository solutions;
    private final SolutionVersionRepository sVersions;
    private final SolutionStepRepository steps;
    private final McqOptionRepository options;
    private final McqExplanationRepository explanations;
    private final QuestionMediaAttachmentRepository qMedia;
    private final SolutionStepMediaAttachmentRepository stepMedia;
    private final MediaAssetRepository media;
    private final MediaStorageRouter storage;
    private final JdbcTemplate db;
    private final AuditService audit;
    private final ObjectMapper mapper;

    public AuthoringService(QuestionRepository questions, QuestionVersionRepository qVersions,
                            SolutionRepository solutions, SolutionVersionRepository sVersions,
                            SolutionStepRepository steps, McqOptionRepository options,
                            McqExplanationRepository explanations,
                            QuestionMediaAttachmentRepository qMedia,
                            SolutionStepMediaAttachmentRepository stepMedia,
                            MediaAssetRepository media, MediaStorageRouter storage,
                            JdbcTemplate db, AuditService audit, ObjectMapper mapper) {
        this.questions = questions;
        this.qVersions = qVersions;
        this.solutions = solutions;
        this.sVersions = sVersions;
        this.steps = steps;
        this.options = options;
        this.explanations = explanations;
        this.qMedia = qMedia;
        this.stepMedia = stepMedia;
        this.media = media;
        this.storage = storage;
        this.db = db;
        this.audit = audit;
        this.mapper = mapper;
    }

    @Transactional
    public AcademicDtos.QuestionVersionDetail updateQuestionVersion(UUID qid, UUID versionId,
                                                                    AuthoringDtos.VersionEditRequest r, UUID actor) {
        QuestionVersion v = qv(qid, versionId);
        mutable(v);
        if (!Objects.equals(v.lockVersion, r.expectedLockVersion()))
            throw conflict("Draft changed by another user. Reload before saving.");
        if (!Objects.equals(v.languageCode, normalizeLanguage(r.languageCode())))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A version language is immutable. Create a new language version instead.");

        v.stem = r.stem().trim();
        v.marks = r.marks();
        try {
            v.metadata = mapper.writeValueAsString(Map.of("finalAnswer", r.finalAnswer() == null ? "" : r.finalAnswer()));
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid final answer metadata");
        }
        try {
            qVersions.saveAndFlush(v);
        } catch (ObjectOptimisticLockingFailureException e) {
            throw conflict("Draft changed by another user. Reload before saving.");
        }
        db.update("""
            insert into question_language_state(question_id,language_code,current_version_id,status,updated_at)
            values(?,?,?,'DRAFT',now())
            on conflict(question_id,language_code) do update set
              current_version_id=excluded.current_version_id,
              status=case when question_language_state.published_version_id=excluded.current_version_id
                          then 'PUBLISHED' else 'DRAFT' end,
              updated_at=now()
            """, qid, v.languageCode, v.getId());
        audit.record(actor, "CONTENT_EDIT", "QUESTION_VERSION", versionId,
                null, Map.of("questionId", qid, "lockVersion", v.lockVersion));
        return detail(v);
    }

    /**
     * Lists every language where either the question version or its matching solution
     * has not been published. This is intentionally based on language-state pointers,
     * not root status fields, because multilingual publication is independent.
     */
    public List<Map<String, Object>> unpublishedContent() {
        return unpublishedContent(null);
    }

    public List<Map<String, Object>> unpublishedContent(UUID chapterId) {
        return db.query("""
            select q.id question_id, q.chapter_id chapter_id, q.question_type, q.status question_status,
                   c.code chapter_code, qls.language_code,
                   qls.current_version_id question_version_id,
                   qls.published_version_id question_published_version_id,
                   qls.status question_language_status,
                   qv.version_no question_version_no, qv.stem,
                   so.id solution_id,
                   sls.current_version_id solution_version_id,
                   sls.published_version_id solution_published_version_id,
                   sls.status solution_language_status,
                   sv.version_no solution_version_no
            from question_language_state qls
            join question q on q.id=qls.question_id
            join chapter c on c.id=q.chapter_id
            left join question_version qv on qv.id=qls.current_version_id
            left join solution so on so.question_id=q.id
            left join solution_language_state sls
              on sls.solution_id=so.id and sls.language_code=qls.language_code
            left join solution_version sv on sv.id=sls.current_version_id
            where q.status <> 'ARCHIVED'
              and (cast(? as uuid) is null or q.chapter_id = ?)
              and (
                qls.current_version_id is not null and
                (qls.published_version_id is null or qls.published_version_id <> qls.current_version_id)
                or
                sls.current_version_id is not null and
                (sls.published_version_id is null or sls.published_version_id <> sls.current_version_id)
              )
            order by c.code, q.id, qls.language_code
            """, (rs, n) -> {
                Map<String,Object> row = new LinkedHashMap<>();
                row.put("questionId", rs.getObject("question_id", UUID.class));
                row.put("chapterId", rs.getObject("chapter_id", UUID.class));
                row.put("questionType", rs.getString("question_type"));
                row.put("questionStatus", rs.getString("question_status"));
                row.put("chapterCode", rs.getString("chapter_code"));
                row.put("languageCode", rs.getString("language_code"));
                row.put("questionVersionId", rs.getObject("question_version_id", UUID.class));
                row.put("questionPublishedVersionId", rs.getObject("question_published_version_id", UUID.class));
                row.put("questionLanguageStatus", rs.getString("question_language_status"));
                row.put("questionVersionNo", rs.getObject("question_version_no"));
                row.put("stem", rs.getString("stem"));
                row.put("solutionId", rs.getObject("solution_id", UUID.class));
                row.put("solutionVersionId", rs.getObject("solution_version_id", UUID.class));
                row.put("solutionPublishedVersionId", rs.getObject("solution_published_version_id", UUID.class));
                row.put("solutionLanguageStatus", rs.getString("solution_language_status"));
                row.put("solutionVersionNo", rs.getObject("solution_version_no"));
                return row;
            }, chapterId, chapterId);
    }

    /** Publish the current question and matching solution language atomically. */
    @Transactional
    public Map<String,Object> publishLanguageBundle(UUID questionId, UUID questionVersionId,
                                                    UUID solutionVersionId, UUID actor) {
        Question question = q(questionId);
        if (question.status == ContentStatus.ARCHIVED)
            throw conflict("Archived questions cannot be published.");
        QuestionVersion qv = qv(questionId, questionVersionId);
        Map<String,Object> qState = db.query("""
            select current_version_id,status from question_language_state
            where question_id=? and language_code=?
            """, rs -> {
                if (!rs.next()) return null;
                Map<String,Object> row = new HashMap<>();
                row.put("currentVersionId", rs.getObject("current_version_id", UUID.class));
                row.put("status", rs.getString("status"));
                return row;
            }, questionId, qv.languageCode);
        if (qState == null || !Objects.equals(qState.get("currentVersionId"), questionVersionId))
            throw conflict("The selected question version is no longer the current language version. Reload the editor.");
        String qStatus = String.valueOf(qState.get("status"));
        if (!Set.of("SUBMITTED", "APPROVED", "PUBLISHED").contains(qStatus))
            throw conflict("Submit the question language before publishing it. Draft or changes-requested versions cannot be published.");
        validateQuestionMedia(questionVersionId);

        Solution solution = solutions.findByQuestionId(questionId).orElse(null);
        UUID publishedSolutionVersionId = null;
        if (solution != null) {
            if (solutionVersionId == null)
                throw conflict("A solution exists, but no matching language version was selected. Save the solution in " + qv.languageCode + " first.");
            SolutionVersion sv = solutionVersion(questionId, solutionVersionId);
            if (!Objects.equals(sv.languageCode, qv.languageCode))
                throw conflict("Question and solution languages must match for a combined publish.");
            Map<String,Object> sState = db.query("""
                select current_version_id,status from solution_language_state
                where solution_id=? and language_code=?
                """, rs -> {
                    if (!rs.next()) return null;
                    Map<String,Object> row = new HashMap<>();
                    row.put("currentVersionId", rs.getObject("current_version_id", UUID.class));
                    row.put("status", rs.getString("status"));
                    return row;
                }, solution.getId(), sv.languageCode);
            if (sState == null || !Objects.equals(sState.get("currentVersionId"), solutionVersionId))
                throw conflict("The selected solution version is not the current version for this language. Save and reload it first.");
            String sStatus = String.valueOf(sState.get("status"));
            if (!Set.of("SUBMITTED", "APPROVED", "PUBLISHED").contains(sStatus))
                throw conflict("Submit the solution for review before publishing the question and solution together.");
            validateSolutionMedia(solutionVersionId);
            db.update("""
                update solution_language_state
                   set published_version_id=current_version_id,status='PUBLISHED',updated_at=now()
                 where solution_id=? and language_code=? and current_version_id=?
                """, solution.getId(), sv.languageCode, solutionVersionId);
            if (solution.publishedVersionId == null) solution.publishedVersionId = solutionVersionId;
            solution.status = ContentStatus.PUBLISHED;
            solutions.saveAndFlush(solution);
            publishedSolutionVersionId = solutionVersionId;
        }

        db.update("""
            update question_language_state
               set published_version_id=current_version_id,status='PUBLISHED',updated_at=now()
             where question_id=? and language_code=? and current_version_id=?
            """, questionId, qv.languageCode, questionVersionId);
        if (question.publishedVersionId == null) question.publishedVersionId = questionVersionId;
        question.status = ContentStatus.PUBLISHED;
        questions.saveAndFlush(question);

        audit.record(actor, "CONTENT_LANGUAGE_BUNDLE_PUBLISHED", "QUESTION", questionId, null,
                Map.of("questionVersionId", questionVersionId.toString(),
                       "solutionVersionId", publishedSolutionVersionId == null ? "" : publishedSolutionVersionId.toString(),
                       "language", qv.languageCode));
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("questionId", questionId);
        result.put("languageCode", qv.languageCode);
        result.put("questionVersionId", questionVersionId);
        result.put("questionStatus", "PUBLISHED");
        result.put("solutionVersionId", publishedSolutionVersionId);
        result.put("solutionStatus", publishedSolutionVersionId == null ? "NO_SOLUTION" : "PUBLISHED");
        return result;
    }

    @Transactional
    public Map<String,Object> transitionSolutionLanguageVersion(UUID questionId, UUID versionId,
                                                                 ContentStatus target, String note, UUID actor) {
        SolutionVersion version = solutionVersion(questionId, versionId);
        Solution solution = version.getSolution();
        Map<String,Object> state = db.query("""
            select current_version_id,status from solution_language_state
            where solution_id=? and language_code=?
            """, rs -> {
                if (!rs.next()) return null;
                Map<String,Object> row = new HashMap<>();
                row.put("currentVersionId", rs.getObject("current_version_id", UUID.class));
                row.put("status", rs.getString("status"));
                return row;
            }, solution.getId(), version.languageCode);
        if (state == null || !Objects.equals(state.get("currentVersionId"), versionId))
            throw conflict("Only the current solution version for this language can move through review.");
        ContentStatus from = ContentStatus.valueOf(String.valueOf(state.get("status")));
        validateTransition(from, target);
        if (target == ContentStatus.PUBLISHED) {
            validateSolutionMedia(versionId);
            db.update("update solution_language_state set published_version_id=?,status='PUBLISHED',updated_at=now() where solution_id=? and language_code=? and current_version_id=?",
                    versionId, solution.getId(), version.languageCode, versionId);
            if (solution.publishedVersionId == null) solution.publishedVersionId = versionId;
            solution.status = ContentStatus.PUBLISHED;
            solutions.saveAndFlush(solution);
        } else {
            db.update("update solution_language_state set status=?,updated_at=now() where solution_id=? and language_code=?",
                    target.name(), solution.getId(), version.languageCode);
        }
        audit.record(actor, "CONTENT_SOLUTION_LANGUAGE_" + target.name(), "SOLUTION_VERSION", versionId,
                Map.of("fromStatus", from.name()), Map.of("toStatus", target.name(), "language", version.languageCode,
                        "note", note == null ? "" : note));
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("questionId", questionId); result.put("solutionVersionId", versionId);
        result.put("languageCode", version.languageCode); result.put("fromStatus", from.name());
        result.put("status", target.name());
        return result;
    }

    public List<Map<String, Object>> languageStates(UUID questionId) {
        q(questionId);
        return db.query("""
            select qls.language_code, qls.current_version_id, qls.published_version_id, qls.status,
                   cv.version_no current_version_no, pv.version_no published_version_no,
                   sls.current_version_id solution_current_version_id,
                   sls.published_version_id solution_published_version_id,
                   sls.status solution_status
            from question_language_state qls
            left join question_version cv on cv.id=qls.current_version_id
            left join question_version pv on pv.id=qls.published_version_id
            left join solution so on so.question_id=qls.question_id
            left join solution_language_state sls on sls.solution_id=so.id and sls.language_code=qls.language_code
            where qls.question_id=? order by qls.language_code
            """, (rs, n) -> {
                Map<String,Object> item = new LinkedHashMap<>();
                item.put("languageCode", rs.getString("language_code"));
                item.put("currentVersionId", rs.getObject("current_version_id"));
                item.put("publishedVersionId", rs.getObject("published_version_id"));
                item.put("status", rs.getString("status"));
                item.put("currentVersionNo", rs.getObject("current_version_no"));
                item.put("publishedVersionNo", rs.getObject("published_version_no"));
                item.put("solutionCurrentVersionId", rs.getObject("solution_current_version_id"));
                item.put("solutionPublishedVersionId", rs.getObject("solution_published_version_id"));
                item.put("solutionStatus", rs.getString("solution_status"));
                return item;
            }, questionId);
    }

    public List<Map<String,Object>> languageReviewQueue(ContentStatus status) {
        return db.query("""
            select q.id question_id, q.question_type, c.code chapter_code,
                   qls.language_code, qls.current_version_id version_id, qls.status,
                   qv.version_no, qv.stem, qv.marks
            from question_language_state qls
            join question q on q.id=qls.question_id
            join chapter c on c.id=q.chapter_id
            join question_version qv on qv.id=qls.current_version_id
            where qls.status=? and q.status<>'ARCHIVED'
            order by c.code, q.id, qls.language_code
            """, (rs,n) -> {
                Map<String,Object> row = new LinkedHashMap<>();
                row.put("questionId", rs.getObject("question_id"));
                row.put("questionType", rs.getString("question_type"));
                row.put("chapterCode", rs.getString("chapter_code"));
                row.put("languageCode", rs.getString("language_code"));
                row.put("versionId", rs.getObject("version_id"));
                row.put("status", rs.getString("status"));
                row.put("versionNo", rs.getInt("version_no"));
                row.put("stem", rs.getString("stem"));
                row.put("marks", rs.getBigDecimal("marks"));
                return row;
            }, status.name());
    }

    @Transactional
    public Map<String, Object> transitionLanguageVersion(UUID questionId, UUID versionId,
                                                          ContentStatus target, String note, UUID actor) {
        Question question = q(questionId);
        if (question.status == ContentStatus.ARCHIVED)
            throw conflict("Archived questions cannot enter a language workflow.");
        QuestionVersion version = qv(questionId, versionId);
        Map<String,Object> state = db.query("""
            select current_version_id,status,published_version_id
            from question_language_state where question_id=? and language_code=?
            """, rs -> {
                if (!rs.next()) return null;
                Map<String,Object> m = new HashMap<>();
                m.put("currentVersionId", rs.getObject("current_version_id", UUID.class));
                m.put("status", rs.getString("status"));
                m.put("publishedVersionId", rs.getObject("published_version_id", UUID.class));
                return m;
            }, questionId, version.languageCode);
        if (state == null || !Objects.equals(state.get("currentVersionId"), versionId))
            throw conflict("Only the current draft of this language can move through review.");
        ContentStatus from = state.get("status") == null ? ContentStatus.DRAFT : ContentStatus.valueOf((String) state.get("status"));
        validateTransition(from, target);
        if (target == ContentStatus.PUBLISHED) {
            validateQuestionMedia(versionId);
            db.update("update question_language_state set published_version_id=?,status='PUBLISHED',updated_at=now() where question_id=? and language_code=?",
                    versionId, questionId, version.languageCode);
            if (question.status != ContentStatus.PUBLISHED || question.publishedVersionId == null) {
                question.publishedVersionId = versionId;
                question.status = ContentStatus.PUBLISHED;
                questions.saveAndFlush(question);
            }
            // The publisher's explicit question-language publish action publishes the
            // matching submitted/approved solution language in the same transaction.
            Solution matchingSolution = solutions.findByQuestionId(questionId).orElse(null);
            if (matchingSolution != null) {
                Map<String,Object> solutionState = db.query("""
                    select current_version_id,status from solution_language_state
                    where solution_id=? and language_code=?
                    """, rs -> {
                        if (!rs.next()) return null;
                        Map<String,Object> row = new HashMap<>();
                        row.put("currentVersionId", rs.getObject("current_version_id", UUID.class));
                        row.put("status", rs.getString("status"));
                        return row;
                    }, matchingSolution.getId(), version.languageCode);
                if (solutionState != null && solutionState.get("currentVersionId") != null) {
                    String solutionStatus = String.valueOf(solutionState.get("status"));
                    if (!Set.of("SUBMITTED", "APPROVED", "PUBLISHED").contains(solutionStatus))
                        throw conflict("The matching solution must be submitted before publishing this question language.");
                    UUID solutionVersionId = (UUID) solutionState.get("currentVersionId");
                    validateSolutionMedia(solutionVersionId);
                    db.update("update solution_language_state set published_version_id=current_version_id,status='PUBLISHED',updated_at=now() where solution_id=? and language_code=? and current_version_id=?",
                            matchingSolution.getId(), version.languageCode, solutionVersionId);
                    if (matchingSolution.publishedVersionId == null) matchingSolution.publishedVersionId = solutionVersionId;
                    matchingSolution.status = ContentStatus.PUBLISHED;
                    solutions.saveAndFlush(matchingSolution);
                }
            }
        } else {
            db.update("update question_language_state set status=?,updated_at=now() where question_id=? and language_code=?",
                    target.name(), questionId, version.languageCode);
        }
        audit.record(actor, "CONTENT_LANGUAGE_" + target.name(), "QUESTION_VERSION", versionId,
                Map.of("fromStatus", from.name()), Map.of("toStatus", target.name(), "language", version.languageCode,
                        "note", note == null ? "" : note));
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("questionId", questionId);
        result.put("versionId", versionId);
        result.put("languageCode", version.languageCode);
        result.put("fromStatus", from.name());
        result.put("status", target.name());
        return result;
    }

    public AcademicDtos.QuestionDetail detailForAdmin(UUID questionId) {
        return detailForAdmin(questionId, null);
    }

    public AcademicDtos.QuestionDetail detailForAdmin(UUID questionId, String requestedLanguage) {
        Question q = q(questionId);
        String language = requestedLanguage == null || requestedLanguage.isBlank()
                ? null : normalizeLanguage(requestedLanguage);
        QuestionVersion v = null;
        if (language != null) {
            UUID versionId = db.query("select current_version_id from question_language_state where question_id=? and language_code=?",
                    rs -> rs.next() ? rs.getObject(1, UUID.class) : null, questionId, language);
            if (versionId != null) v = qVersions.findById(versionId).orElse(null);
            if (v == null) {
                List<QuestionVersion> versions = qVersions.findByQuestionIdAndLanguageCodeOrderByVersionNoDesc(questionId, language);
                if (!versions.isEmpty()) v = versions.get(0);
            }
        } else {
            UUID versionId = q.currentVersionId != null ? q.currentVersionId : q.publishedVersionId;
            v = versionId == null ? null : qVersions.findById(versionId).orElse(null);
        }
        Solution solution = solutions.findByQuestionId(q.getId()).orElse(null);
        SolutionVersion sv = null;
        if (solution != null) {
            UUID versionId = null;
            if (language != null) {
                versionId = db.query("select current_version_id from solution_language_state where solution_id=? and language_code=?",
                        rs -> rs.next() ? rs.getObject(1, UUID.class) : null, solution.getId(), language);
                if (versionId == null) {
                    List<SolutionVersion> versions = sVersions.findBySolutionIdAndLanguageCodeOrderByVersionNoDesc(solution.getId(), language);
                    if (!versions.isEmpty()) versionId = versions.get(0).getId();
                }
            } else versionId = solution.currentVersionId != null ? solution.currentVersionId : solution.publishedVersionId;
            if (versionId != null) sv = sVersions.findById(versionId).orElse(null);
        }
        AcademicDtos.QuestionVersionDetail qvd = v == null ? null : detail(v);
        AcademicDtos.SolutionDetail sd = solution == null ? null : new AcademicDtos.SolutionDetail(
                solution.getId(), solution.status, solution.currentVersionId, sv == null ? null : solutionDetail(sv), solution.publishedVersionId);
        return new AcademicDtos.QuestionDetail(q.getId(), q.getChapter().getId(), q.getChapter().getCode(),
                null, q.questionType, q.difficulty, q.status, qvd, sd, q.publishedVersionId);
    }

    @Transactional
    public AcademicDtos.SolutionVersionDetail updateSolutionVersion(UUID qid, UUID versionId,
                                                                    AuthoringDtos.SolutionEditRequest r, UUID actor) {
        SolutionVersion v = solutionVersion(qid, versionId);
        mutable(v);
        if (!Objects.equals(v.lockVersion, r.expectedLockVersion()))
            throw conflict("Draft changed by another user. Reload before saving.");
        if (!Objects.equals(v.languageCode, normalizeLanguage(r.languageCode())))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "A solution version language is immutable. Create a new language version instead.");

        v.summary = r.summary();
        if (r.finalAnswer() != null) {
            try {
                v.metadata = mapper.writeValueAsString(Map.of("finalAnswer", r.finalAnswer()));
            } catch (Exception ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid solution final answer");
            }
        }
        List<SolutionStep> old = steps.findAll().stream()
                .filter(x -> x.getSolutionVersion() != null && Objects.equals(x.getSolutionVersion().getId(), v.getId()))
                .toList();
        Map<Integer, SolutionStep> byNo = new HashMap<>();
        for (SolutionStep st : old) byNo.put(st.stepNo, st);
        Set<Integer> retained = new HashSet<>();
        for (var sr : r.steps() == null ? List.<AcademicDtos.SolutionStepRequest>of() : r.steps()) {
            if (sr.body() == null || sr.body().isBlank())
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solution step body is required");
            SolutionStep st = byNo.get(sr.stepNo());
            if (st == null) {
                st = new SolutionStep();
                st.solutionVersion = v;
            }
            st.stepNo = sr.stepNo();
            st.title = sr.title();
            st.body = sr.body().trim();
            steps.save(st);
            retained.add(sr.stepNo());
        }
        for (SolutionStep st : old) {
            if (!retained.contains(st.stepNo)) {
                stepMedia.deleteAll(stepMedia.findBySolutionStepIdOrderByDisplayOrderAsc(st.id));
                steps.delete(st);
            }
        }
        try {
            sVersions.saveAndFlush(v);
        } catch (ObjectOptimisticLockingFailureException e) {
            throw conflict("Draft changed by another user. Reload before saving.");
        }
        db.update("""
            insert into solution_language_state(solution_id,language_code,current_version_id,status,updated_at)
            values(?,?,?,'DRAFT',now())
            on conflict(solution_id,language_code) do update set
              current_version_id=excluded.current_version_id,
              status=case when solution_language_state.published_version_id=excluded.current_version_id
                          then 'PUBLISHED' else 'DRAFT' end,
              updated_at=now()
            """, v.getSolution().getId(), v.languageCode, v.getId());
        audit.record(actor, "CONTENT_EDIT", "SOLUTION_VERSION", versionId, null, Map.of("questionId", qid, "lockVersion", v.lockVersion));
        return solutionDetail(v);
    }

    public AuthoringDtos.HistoryResponse history(UUID qid) {
        Question q = q(qid);
        List<AuthoringDtos.VersionHistoryItem> versions = qVersions.findAll().stream()
                .filter(v -> v.getQuestion() != null && Objects.equals(v.getQuestion().getId(), q.getId()))
                .sorted(Comparator.comparingInt(QuestionVersion::getVersionNo).reversed())
                .map(this::versionItem)
                .toList();

        List<AuthoringDtos.ReviewEventDto> events = db.query(
                "select id,question_id,actor_user_id,from_status,to_status,note,created_at from content_review_event where question_id=? order by created_at desc",
                (rs, n) -> new AuthoringDtos.ReviewEventDto(rs.getObject("id", UUID.class), rs.getObject("question_id", UUID.class),
                        rs.getObject("actor_user_id", UUID.class), status(rs.getString("from_status")), status(rs.getString("to_status")),
                        rs.getString("note"), rs.getObject("created_at", OffsetDateTime.class)), qid);
        List<AuthoringDtos.ReviewCommentDto> comments = db.query(
                "select id,question_id,version_id,actor_user_id,body,created_at from content_review_comment where question_id=? order by created_at asc",
                (rs, n) -> new AuthoringDtos.ReviewCommentDto(rs.getObject("id", UUID.class), rs.getObject("question_id", UUID.class),
                        rs.getObject("version_id", UUID.class), rs.getObject("actor_user_id", UUID.class),
                        rs.getString("body"), rs.getObject("created_at", OffsetDateTime.class)), qid);
        return new AuthoringDtos.HistoryResponse(qid, q.status, q.currentVersionId, q.publishedVersionId, versions, events, comments);
    }

    @Transactional
    public AuthoringDtos.ReviewCommentDto comment(UUID qid, AuthoringDtos.CommentRequest r, UUID actor) {
        q(qid);
        if (r.versionId() != null) qv(qid, r.versionId());
        UUID id = UUID.randomUUID();
        db.update("insert into content_review_comment(id,question_id,version_id,actor_user_id,body) values(?,?,?,?,?)",
                id, qid, r.versionId(), actor, r.body().trim());
        audit.record(actor, "CONTENT_COMMENT", "QUESTION", qid, null, Map.of("versionId", r.versionId() == null ? "" : r.versionId().toString()));
        return db.queryForObject("select id,question_id,version_id,actor_user_id,body,created_at from content_review_comment where id=?",
                (rs, n) -> new AuthoringDtos.ReviewCommentDto(rs.getObject("id", UUID.class), rs.getObject("question_id", UUID.class),
                        rs.getObject("version_id", UUID.class), rs.getObject("actor_user_id", UUID.class), rs.getString("body"),
                        rs.getObject("created_at", OffsetDateTime.class)), id);
    }

    public AuthoringDtos.DiffResponse diff(UUID qid, UUID fromId, UUID toId) {
        QuestionVersion a = qv(qid, fromId), b = qv(qid, toId);
        return new AuthoringDtos.DiffResponse(qid, versionItem(a), versionItem(b),
                !Objects.equals(a.stem, b.stem), !Objects.equals(a.marks, b.marks));
    }

    @Transactional
    public AcademicDtos.QuestionDetail transition(UUID qid, AuthoringDtos.ReviewActionRequest r, UUID actor) {
        Question q = q(qid);
        ContentStatus from = q.status, to = r.targetStatus();
        validateTransition(from, to);
        QuestionVersion activeVersion = q.currentVersionId == null ? null : qVersions.findById(q.currentVersionId).orElse(null);
        if (to == ContentStatus.PUBLISHED) {
            validatePublish(q);
            if (activeVersion != null) {
                List<UUID> approvedVersions = db.query("select current_version_id from question_language_state where question_id=? and status='APPROVED' and current_version_id is not null",
                        (rs,n) -> rs.getObject(1, UUID.class), qid);
                for (UUID approvedVersion : approvedVersions) validateQuestionMedia(approvedVersion);
                int published = db.update("update question_language_state set published_version_id=current_version_id,status='PUBLISHED',updated_at=now() where question_id=? and status='APPROVED' and current_version_id is not null", qid);
                if (published == 0) {
                    db.update("""
                        insert into question_language_state(question_id,language_code,current_version_id,published_version_id,status,updated_at)
                        values(?,?,?,?,'PUBLISHED',now())
                        on conflict(question_id,language_code) do update set current_version_id=excluded.current_version_id,
                          published_version_id=excluded.published_version_id,status='PUBLISHED',updated_at=now()
                        """, qid, activeVersion.languageCode, activeVersion.getId(), activeVersion.getId());
                }
            }
            if (q.publishedVersionId == null) q.publishedVersionId = q.currentVersionId;
            // Keep the legacy whole-question publish path consistent with the
            // per-language path: publish matching submitted/approved solutions too.
            Solution matchingSolution = solutions.findByQuestionId(qid).orElse(null);
            if (matchingSolution != null) {
                List<Map<String,Object>> matchingVersions = db.query("""
                    select sls.language_code, sls.current_version_id
                    from question_language_state qls
                    join solution_language_state sls
                      on sls.solution_id=? and sls.language_code=qls.language_code
                    where qls.question_id=?
                      and qls.published_version_id=qls.current_version_id
                      and sls.current_version_id is not null
                      and sls.status in ('SUBMITTED','APPROVED','PUBLISHED')
                    """, (rs,n) -> {
                        Map<String,Object> row = new HashMap<>();
                        row.put("languageCode", rs.getString("language_code"));
                        row.put("versionId", rs.getObject("current_version_id", UUID.class));
                        return row;
                    }, matchingSolution.getId(), qid);
                for (Map<String,Object> item : matchingVersions) {
                    UUID solutionVersionId = (UUID) item.get("versionId");
                    String solutionLanguage = String.valueOf(item.get("languageCode"));
                    validateSolutionMedia(solutionVersionId);
                    db.update("update solution_language_state set published_version_id=current_version_id,status='PUBLISHED',updated_at=now() where solution_id=? and language_code=? and current_version_id=?",
                            matchingSolution.getId(), solutionLanguage, solutionVersionId);
                    if (matchingSolution.publishedVersionId == null) matchingSolution.publishedVersionId = solutionVersionId;
                }
                if (!matchingVersions.isEmpty()) {
                    matchingSolution.status = ContentStatus.PUBLISHED;
                    solutions.saveAndFlush(matchingSolution);
                }
            }
        } else if (activeVersion != null) {
            db.update("""
                insert into question_language_state(question_id,language_code,current_version_id,status,updated_at)
                values(?,?,?, ?,now())
                on conflict(question_id,language_code) do update set
                  current_version_id=excluded.current_version_id,status=excluded.status,updated_at=now()
                """, qid, activeVersion.languageCode, activeVersion.getId(), to.name());
            db.update("update question_language_state set status=?,updated_at=now() where question_id=? and current_version_id is not null and (published_version_id is null or current_version_id<>published_version_id) and status<>'ARCHIVED'",
                    to.name(), qid);
        }
        q.status = to;
        questions.saveAndFlush(q);
        UUID event = UUID.randomUUID();
        db.update("insert into content_review_event(id,question_id,actor_user_id,from_status,to_status,note) values(?,?,?,?,?,?)",
                event, qid, actor, from.name(), to.name(), r.note());
        audit.record(actor, "CONTENT_" + to.name(), "QUESTION", qid,
                Map.of("status", from.name()), Map.of("status", to.name(), "note", r.note() == null ? "" : r.note()));
        QuestionVersion v = q.currentVersionId == null ? null : qVersions.findById(q.currentVersionId).orElse(null);
        return new AcademicDtos.QuestionDetail(q.getId(), q.getChapter().getId(), q.getChapter().getCode(), null, q.questionType, q.difficulty, q.status,
                v == null ? null : detail(v), null, q.publishedVersionId);
    }

    @Transactional
    public AcademicDtos.QuestionDetail rollback(UUID qid, AuthoringDtos.RollbackRequest r, UUID actor) {
        Question q = q(qid);
        QuestionVersion source = qv(qid, r.targetVersionId());
        int next = qVersions.countByQuestionIdAndLanguageCode(qid, source.languageCode) + 1;

        QuestionVersion v = new QuestionVersion();
        v.question = q;
        v.versionNo = next;
        v.languageCode = source.languageCode;
        v.stem = source.stem;
        v.marks = source.marks;
        v.metadata = source.metadata;
        v.createdBy = actor;
        v = qVersions.saveAndFlush(v);

        var sourceOptions = options.findAll().stream()
                .filter(x -> x.getQuestionVersion() != null && Objects.equals(x.getQuestionVersion().getId(), source.getId()))
                .toList();
        for (var o : sourceOptions) {
            McqOption n = new McqOption();
            n.questionVersion = v;
            n.optionKey = o.optionKey;
            n.optionText = o.optionText;
            n.correct = o.correct;
            n.displayOrder = o.displayOrder;
            options.save(n);
        }

        var sourceExplanations = explanations.findAll().stream()
                .filter(x -> x.getQuestionVersion() != null && Objects.equals(x.getQuestionVersion().getId(), source.getId()))
                .toList();
        for (var e : sourceExplanations) {
            McqExplanation n = new McqExplanation();
            n.questionVersion = v;
            n.languageCode = e.languageCode;
            n.explanation = e.explanation;
            explanations.save(n);
        }

        for (var a : qMedia.findByQuestionVersionIdOrderByDisplayOrderAsc(source.getId())) {
            if (a.getMediaAsset() == null) continue;
            MediaAsset asset = media.findById(a.getMediaAsset().getId()).orElseThrow();
            qMedia.save(new QuestionMediaAttachment(v, asset, a.displayOrder, a.attachmentRole));
        }

        q.currentVersionId = v.getId();
        q.status = ContentStatus.DRAFT;
        q = questions.saveAndFlush(q);
        db.update("""
            insert into question_language_state(question_id,language_code,current_version_id,status,updated_at)
            values(?,?,?,'DRAFT',now())
            on conflict(question_id,language_code) do update set
              current_version_id=excluded.current_version_id,status='DRAFT',updated_at=now()
            """, qid, v.languageCode, v.getId());

        audit.record(actor, "CONTENT_ROLLBACK", "QUESTION", qid,
                Map.of("fromVersionId", source.getId()), Map.of("newVersionId", v.getId()));

        return new AcademicDtos.QuestionDetail(
                q.getId(), q.getChapter().getId(), q.getChapter().getCode(), null,
                q.questionType, q.difficulty, q.status, detail(v), null, q.publishedVersionId
        );
    }


    private void validatePublish(Question q) {
        if (q.currentVersionId == null) throw conflict("Question needs a current version before publishing");
        QuestionVersion v = qVersions.findById(q.currentVersionId).orElseThrow();
        validateQuestionMedia(v.id);
        solutions.findByQuestionId(q.id).ifPresent(s -> {
            if (s.currentVersionId != null) validateSolutionMedia(s.currentVersionId);
        });
    }

    private void validateQuestionMedia(UUID versionId) {
        for (var a : qMedia.findByQuestionVersionIdOrderByDisplayOrderAsc(versionId)) {
            if (a.getMediaAsset() == null) continue;
            MediaAsset m = media.findById(a.getMediaAsset().getId())
                    .orElseThrow(() -> conflict("Referenced media asset is missing"));
            System.out.println("QMedia check -> id: " + m.getId()
                    + ", state: " + m.getLifecycleState()
                    + ", key: " + m.getStorageKey());
            if (m.getLifecycleState() != MediaEnums.LifecycleState.READY)
                throw conflict("Referenced media asset is not ready");
            try {
                boolean exists = storage.exists(m.getStorageKey());
                System.out.println("QMedia storage.exists(" + m.getStorageKey() + ") -> " + exists);
                if (!exists)
                    throw conflict("Referenced media object is not accessible");
            } catch (Exception e) {
                System.out.println("QMedia storage error -> " + e.getClass().getName() + ": " + e.getMessage());
                throw conflict("Referenced media object is not accessible");
            }
        }
    }

    private void validateSolutionMedia(UUID versionId) {
        var versionSteps = steps.findAll().stream()
                .filter(x -> x.getSolutionVersion() != null && Objects.equals(x.getSolutionVersion().getId(), versionId))
                .toList();

        for (var step : versionSteps) {
            for (var a : stepMedia.findBySolutionStepIdOrderByDisplayOrderAsc(step.getId())) {
                if (a.getMediaAsset() == null) continue;
                MediaAsset m = media.findById(a.getMediaAsset().getId())
                        .orElseThrow(() -> conflict("Referenced media asset is missing"));
                System.out.println("SMedia check -> step: " + step.getId()
                        + ", id: " + m.getId()
                        + ", state: " + m.getLifecycleState()
                        + ", key: " + m.getStorageKey());
                if (m.getLifecycleState() != MediaEnums.LifecycleState.READY)
                    throw conflict("Referenced media asset is not ready");
                try {
                    boolean exists = storage.exists(m.getStorageKey());
                    System.out.println("SMedia storage.exists(" + m.getStorageKey() + ") -> " + exists);
                    if (!exists)
                        throw conflict("Referenced media object is not accessible");
                } catch (Exception e) {
                    System.out.println("SMedia storage error -> " + e.getClass().getName() + ": " + e.getMessage());
                    throw conflict("Referenced media object is not accessible");
                }
            }
        }
    }


    private void validateTransition(ContentStatus from, ContentStatus to) {
        boolean ok = switch (from) {
            case DRAFT -> to == ContentStatus.SUBMITTED || to == ContentStatus.ARCHIVED;
            case SUBMITTED -> to == ContentStatus.CHANGES_REQUESTED || to == ContentStatus.APPROVED;
            case CHANGES_REQUESTED -> to == ContentStatus.SUBMITTED || to == ContentStatus.ARCHIVED;
            case APPROVED -> to == ContentStatus.PUBLISHED || to == ContentStatus.CHANGES_REQUESTED;
            case PUBLISHED -> to == ContentStatus.ARCHIVED;
            case ARCHIVED -> false;
        };
        if (!ok) throw conflict("Invalid workflow transition: " + from + " -> " + to);
    }

    private QuestionVersion qv(UUID qid, UUID id) {
        QuestionVersion v = qVersions.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question version not found"));
        if (v.getQuestion() == null || !Objects.equals(v.getQuestion().getId(), qid)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Version does not belong to question");
        }
        return v;
    }

    private SolutionVersion solutionVersion(UUID qid, UUID id) {
        SolutionVersion v = sVersions.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Solution version not found"));
        if (v.getSolution() == null || v.getSolution().getQuestion() == null || !Objects.equals(v.getSolution().getQuestion().getId(), qid)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Version does not belong to question");
        }
        return v;
    }

    private Question q(UUID id) {
        return questions.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));
    }

    private void mutable(QuestionVersion v) {
        if (v.getQuestion() != null && Objects.equals(v.getQuestion().getPublishedVersionId(), v.getId())
                || Boolean.TRUE.equals(db.queryForObject(
                    "select exists(select 1 from question_language_state where published_version_id=?)",
                    Boolean.class, v.getId()))) {
            throw conflict("Published question version is immutable");
        }
    }

    private void mutable(SolutionVersion v) {
        if (v.getSolution() != null && Objects.equals(v.getSolution().getPublishedVersionId(), v.getId())
                || Boolean.TRUE.equals(db.queryForObject(
                    "select exists(select 1 from solution_language_state where published_version_id=?)",
                    Boolean.class, v.getId()))) {
            throw conflict("Published solution version is immutable");
        }
    }

    private ResponseStatusException conflict(String m) {
        return new ResponseStatusException(HttpStatus.CONFLICT, m);
    }

    private String normalizeLanguage(String s) {
        String language = s == null ? "" : s.trim().toLowerCase(Locale.ROOT);
        if (!Set.of("bn", "en").contains(language))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "languageCode must be bn or en");
        return language;
    }

    private ContentStatus status(String s) {
        return s == null ? null : ContentStatus.valueOf(s);
    }

    private AuthoringDtos.VersionHistoryItem versionItem(QuestionVersion v) {
        return new AuthoringDtos.VersionHistoryItem(v.id, v.versionNo, v.languageCode, v.stem, v.marks, v.lockVersion);
    }

    private AcademicDtos.QuestionVersionDetail detail(QuestionVersion v) {
        var os = options.findAll().stream()
                .filter(x -> x.getQuestionVersion() != null && Objects.equals(x.getQuestionVersion().getId(), v.getId()))
                .sorted(Comparator.comparingInt(x -> x.displayOrder))
                .map(x -> new AcademicDtos.McqOptionDto(x.getId(), x.optionKey, x.optionText, x.correct, x.displayOrder))
                .toList();

        var es = explanations.findAll().stream()
                .filter(x -> x.getQuestionVersion() != null && Objects.equals(x.getQuestionVersion().getId(), v.getId()))
                .map(x -> new AcademicDtos.McqExplanationDto(x.getId(), x.languageCode, x.explanation))
                .toList();

        var ms = qMedia.findByQuestionVersionIdOrderByDisplayOrderAsc(v.getId()).stream()
                .map(a -> a.getMediaAsset() == null ? null : media.findById(a.getMediaAsset().getId())
                        .map(m -> new MediaDtos.MediaAssetResponse(
                                m.getId(), a.attachmentRole, a.displayOrder, m.caption, m.altText,
                                m.width == null ? 0 : m.width, m.height == null ? 0 : m.height, m.byteSize, m.mimeType,
                                m.checksumSha256,
                                m.getLifecycleState() != null ? m.getLifecycleState().name() : "PENDING",
                                "/api/v1/media/" + m.getId(),
                                media.questionUsage(m.getId()) + media.stepUsage(m.getId())))
                        .orElse(null))
                .filter(Objects::nonNull)
                .toList();

        return new AcademicDtos.QuestionVersionDetail(v.getId(), v.versionNo, v.languageCode, v.stem, v.marks, extractFinalAnswer(v.metadata), v.lockVersion, os, es, ms);
    }


    private AcademicDtos.SolutionVersionDetail solutionDetail(SolutionVersion v) {
        var ss = steps.findAll().stream()
                .filter(x -> x.getSolutionVersion() != null && Objects.equals(x.getSolutionVersion().getId(), v.getId()))
                .sorted(Comparator.comparingInt(x -> x.stepNo))
                .map(x -> {
                    var stepAssets = stepMedia.findBySolutionStepIdOrderByDisplayOrderAsc(x.getId()).stream()
                            .map(a -> a.getMediaAsset() == null ? null : media.findById(a.getMediaAsset().getId())
                                    .map(m -> new MediaDtos.MediaAssetResponse(
                                            m.getId(), a.attachmentRole, a.displayOrder, m.caption, m.altText,
                                            m.width == null ? 0 : m.width, m.height == null ? 0 : m.height,
                                            m.byteSize, m.mimeType, m.checksumSha256,
                                            m.getLifecycleState() == null ? "PENDING" : m.getLifecycleState().name(),
                                            "/api/v1/media/" + m.getId(),
                                            media.questionUsage(m.getId()) + media.stepUsage(m.getId())))
                                    .orElse(null))
                            .filter(Objects::nonNull).toList();
                    return new AcademicDtos.SolutionStepDto(x.getId(), x.stepNo, x.title, x.body, stepAssets);
                })
                .toList();

        String finalAnswer = extractFinalAnswer(v.metadata);

        return new AcademicDtos.SolutionVersionDetail(
                v.getId(),
                v.versionNo,
                v.languageCode,
                v.summary,
                finalAnswer,
                v.lockVersion,
                ss
        );
    }

    private String extractFinalAnswer(String metadataJson) {
        if (metadataJson == null || metadataJson.isBlank()) {
            return null;
        }
        try {
            var node = mapper.readTree(metadataJson);
            if (node != null && node.hasNonNull("finalAnswer")) {
                String value = node.get("finalAnswer").asText().trim();
                return value.isEmpty() ? null : value;
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Review queue: list questions by status with full QuestionSummary fields
     * (languageCode, stemPreview, marks, versionNo, hasSolution) populated from current version.
     */
    @Transactional(Transactional.TxType.SUPPORTS)
    public List<AcademicDtos.QuestionSummary> reviewQueue(ContentStatus status) {
        return questions.findByStatusOrderByIdAsc(status).stream().map(q -> {
            UUID versionId = q.currentVersionId != null ? q.currentVersionId : q.publishedVersionId;
            QuestionVersion version = versionId == null ? null : qVersions.findById(versionId).orElse(null);
            boolean hasSolution = solutions.findByQuestionId(q.getId()).isPresent();
            String stem = version == null || version.stem == null ? null
                    : (version.stem.length() > 800 ? version.stem.substring(0, 800) + "…" : version.stem);
            return new AcademicDtos.QuestionSummary(
                    q.getId(),
                    q.chapter.id,
                    q.chapter.code,
                    q.questionType,
                    q.difficulty,
                    q.status,
                    q.currentVersionId,
                    version == null ? null : version.languageCode,
                    stem,
                    version == null ? null : version.marks,
                    version == null ? null : version.versionNo,
                    hasSolution
            );
        }).toList();
    }

}
