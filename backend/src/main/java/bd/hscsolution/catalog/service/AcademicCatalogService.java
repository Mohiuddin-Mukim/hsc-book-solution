package bd.hscsolution.catalog.service;

import bd.hscsolution.catalog.dto.AcademicDtos.*;
import bd.hscsolution.catalog.dto.PublicCatalogDtos;
import bd.hscsolution.catalog.entity.*;
import bd.hscsolution.catalog.repository.*;
import bd.hscsolution.security.AuditService;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.*;

import static bd.hscsolution.catalog.entity.AcademicEnums.*;

@Service
public class AcademicCatalogService {
    private final SubjectRepository subjects;
    private final PaperRepository papers;
    private final BookRepository books;
    private final BookEditionRepository editions;
    private final ChapterRepository chapters;
    private final TopicRepository topics;
    private final QuestionRepository questions;
    private final QuestionVersionRepository qVersions;
    private final SolutionRepository solutions;
    private final SolutionVersionRepository sVersions;
    private final McqOptionRepository options;
    private final McqExplanationRepository explanations;
    private final SolutionStepRepository steps;
    private final AuditService audit;
    private final bd.hscsolution.catalog.repository.TagRepository tags;
    private final bd.hscsolution.catalog.repository.QuestionTagRepository questionTags;
    private final bd.hscsolution.media.QuestionMediaAttachmentRepository questionMedia;
    private final bd.hscsolution.media.SolutionStepMediaAttachmentRepository stepMedia;
    private final bd.hscsolution.media.MediaAssetRepository mediaAssets;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final JdbcTemplate db;

    public AcademicCatalogService(SubjectRepository subjects, PaperRepository papers, BookRepository books, BookEditionRepository editions, ChapterRepository chapters, TopicRepository topics, QuestionRepository questions, QuestionVersionRepository qVersions, SolutionRepository solutions, SolutionVersionRepository sVersions, McqOptionRepository options, McqExplanationRepository explanations, SolutionStepRepository steps, AuditService audit, bd.hscsolution.catalog.repository.TagRepository tags, bd.hscsolution.catalog.repository.QuestionTagRepository questionTags,
                                  bd.hscsolution.media.QuestionMediaAttachmentRepository questionMedia,
                                  bd.hscsolution.media.SolutionStepMediaAttachmentRepository stepMedia,
                                  bd.hscsolution.media.MediaAssetRepository mediaAssets, JdbcTemplate db) {
        this.subjects = subjects;
        this.papers = papers;
        this.books = books;
        this.editions = editions;
        this.chapters = chapters;
        this.topics = topics;
        this.questions = questions;
        this.qVersions = qVersions;
        this.solutions = solutions;
        this.sVersions = sVersions;
        this.options = options;
        this.explanations = explanations;
        this.steps = steps;
        this.audit = audit;
        this.tags = tags;
        this.questionTags = questionTags;
        this.questionMedia = questionMedia;
        this.stepMedia = stepMedia;
        this.mediaAssets = mediaAssets;
        this.db = db;
    }

    public Page<TagResponse> tags(int page, int size) {
        return tags.findAll(PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("code"))).map(t -> new TagResponse(t.id, t.code, t.label));
    }

    @Transactional
    public TagResponse createTag(TagRequest r, UUID actor) {
        Tag t = new Tag();
        t.code = norm(r.code());
        t.label = r.label().trim();
        tags.save(t);
        audit.record(actor, "CONTENT_CREATE", "TAG", t.id, null, Map.of("code", t.code));
        return new TagResponse(t.id, t.code, t.label);
    }

    @Transactional
    public void attachTag(UUID qid, UUID versionId, UUID tagId, UUID actor) {
        QuestionVersion v = or404(qVersions.findById(versionId), "Question version");
        if (v.getQuestion() == null || !java.util.Objects.equals(v.getQuestion().getId(), qid))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Version does not belong to question");
        Tag t = or404(tags.findById(tagId), "Tag");
        questionTags.save(new QuestionTag(new QuestionTag.Key(v.id, t.id)));
        audit.record(actor, "CONTENT_EDIT", "QUESTION_TAG", v.id, null, Map.of("tagId", tagId));
    }

    private <T> T or404(Optional<T> x, String what) {
        return x.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, what + " not found"));
    }

    public Page<SubjectResponse> subjects(int page, int size) {
        return subjects.findAll(PageRequest.of(page, Math.min(size, 100), Sort.by("displayOrder").ascending())).map(s -> new SubjectResponse(s.id, s.code, s.name, s.displayOrder, s.active));
    }

    @Transactional
    public SubjectResponse createSubject(SubjectRequest r, UUID actor) {
        Subject s = new Subject();
        s.code = norm(r.code());
        s.name = r.name().trim();
        s.displayOrder = r.displayOrder();
        s.active = r.active();
        subjects.save(s);
        audit.record(actor, "CONTENT_CREATE", "SUBJECT", s.id, null, Map.of("code", s.code));
        return new SubjectResponse(s.id, s.code, s.name, s.displayOrder, s.active);
    }

    @Transactional
    public SubjectResponse updateSubject(UUID id, SubjectRequest r, UUID actor) {
        Subject s = or404(subjects.findById(id), "Subject");
        Map<String, Object> before = Map.of("code", s.code, "name", s.name, "active", s.active);
        s.code = norm(r.code());
        s.name = r.name().trim();
        s.displayOrder = r.displayOrder();
        s.active = r.active();
        subjects.save(s);
        audit.record(actor, "CONTENT_EDIT", "SUBJECT", id, before, Map.of("code", s.code, "name", s.name, "active", s.active));
        return new SubjectResponse(s.id, s.code, s.name, s.displayOrder, s.active);
    }

    public Page<PaperResponse> papers(UUID subjectId, int page, int size) {
        if (subjectId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "subjectId is required to list papers");
        }
        return papers.findBySubjectIdOrderByDisplayOrderAsc(subjectId,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)))
                .map(p -> new PaperResponse(p.getId(), p.getSubject().getId(), p.getSubject().getCode(), p.code, p.name, p.paperNumber, p.displayOrder, p.coverMediaAssetId));
    }


    @Transactional
    public PaperResponse createPaper(PaperRequest r, UUID actor) {
        Paper p = new Paper();
        p.subject = or404(subjects.findById(r.subjectId()), "Subject");
        p.code = norm(r.code());
        p.name = r.name().trim();
        p.paperNumber = r.paperNumber();
        p.displayOrder = r.displayOrder();
        p = papers.saveAndFlush(p);
        audit.record(actor, "CONTENT_CREATE", "PAPER", p.getId(), null, Map.of("subjectId", p.getSubject().getId(), "code", p.code));
        return to(p);
    }

    public Page<BookResponse> books(UUID subjectId, int page, int size) {
        Page<Book> p = subjectId == null
                ? books.findAll(PageRequest.of(page, Math.min(size, 100), Sort.by("title")))
                : books.findBySubjectIdOrderByTitleAsc(subjectId, PageRequest.of(page, Math.min(size, 100)));
        return p.map(b -> new BookResponse(
                b.getId(),
                b.getSubject().getId(),
                b.paperId,
                b.title,
                b.titleEn,
                b.titleBn,
                b.publisher,
                b.isbn
        ));
    }

    @Transactional
    public BookResponse createBook(BookRequest r, UUID actor) {
        Book b = new Book();
        b.subject = or404(subjects.findById(r.subjectId()), "Subject");
        if (r.paperId() != null) {
            Paper selectedPaper = or404(papers.findById(r.paperId()), "Paper");
            if (!selectedPaper.getSubject().getId().equals(r.subjectId())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected paper does not belong to the selected subject");
            }
            b.paperId = r.paperId();
        }
        b.title = r.title().trim();
        b.titleEn = (r.titleEn() != null && !r.titleEn().isBlank()) ? r.titleEn().trim() : b.title;
        b.titleBn = (r.titleBn() != null && !r.titleBn().isBlank()) ? r.titleBn().trim() : b.title;
        b.publisher = r.publisher();
        b.isbn = r.isbn();
        b = books.saveAndFlush(b);
        audit.record(actor, "CONTENT_CREATE", "BOOK", b.getId(), null, Map.of("title", b.title));
        return new BookResponse(b.getId(), b.getSubject().getId(), b.paperId, b.title, b.titleEn, b.titleBn, b.publisher, b.isbn);
    }

    @Transactional
    public EditionResponse createEdition(UUID bookId, EditionRequest r, UUID actor) {
        BookEdition e = new BookEdition();
        e.book = or404(books.findById(bookId), "Book");
        e.editionLabel = r.editionLabel().trim();
        e.publicationYear = r.publicationYear();
        e = editions.saveAndFlush(e);
        return new EditionResponse(e.getId(), e.getBook().getId(), e.editionLabel, e.publicationYear);
    }

    public Page<ChapterResponse> chapters(UUID paperId, int page, int size) {
        if (paperId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "paperId is required to list chapters");
        }
        Page<Chapter> p = chapters.findByPaperIdAndActiveTrueOrderByDisplayOrderAsc(paperId,
                PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100)));
        return p.map(c -> new ChapterResponse(c.getId(), c.getPaper().getId(), c.getPaper().getCode(), c.code, c.title, c.titleEn, c.titleBn, c.displayOrder, c.coverMediaAssetId));
    }

    @Transactional
    public ChapterResponse createChapter(ChapterRequest r, UUID actor) {
        Chapter c = new Chapter();
        c.paper = or404(papers.findById(r.paperId()), "Paper");
        c.code = norm(r.code());
        c.title = r.title().trim();
        c.titleEn = (r.titleEn() != null && !r.titleEn().isBlank()) ? r.titleEn().trim() : c.title;
        c.titleBn = (r.titleBn() != null && !r.titleBn().isBlank()) ? r.titleBn().trim() : c.title;
        c.displayOrder = r.displayOrder();
        c = chapters.saveAndFlush(c);
        audit.record(actor, "CONTENT_CREATE", "CHAPTER", c.getId(), null, Map.of("paperId", c.getPaper().getId(), "code", c.code));
        return new ChapterResponse(c.getId(), c.getPaper().getId(), c.getPaper().getCode(), c.code, c.title, c.titleEn, c.titleBn, c.displayOrder, c.coverMediaAssetId);
    }

    public Page<TopicResponse> topics(UUID chapterId, int page, int size) {
        Page<Topic> p = topics.findByChapterIdOrderByDisplayOrderAsc(chapterId, PageRequest.of(page, Math.min(size, 100)));
        return p.map(t -> new TopicResponse(t.getId(), t.getChapter().getId(), t.code, t.title, t.displayOrder));
    }

    @Transactional
    public TopicResponse createTopic(TopicRequest r, UUID actor) {
        Topic t = new Topic();
        t.chapter = or404(chapters.findById(r.chapterId()), "Chapter");
        t.code = norm(r.code());
        t.title = r.title().trim();
        t.displayOrder = r.displayOrder();
        t = topics.saveAndFlush(t);
        return new TopicResponse(t.getId(), t.getChapter().getId(), t.code, t.title, t.displayOrder);
    }

    @Transactional
    public QuestionDetail createQuestion(QuestionCreateRequest r, UUID actor) {
        Chapter c = or404(chapters.findById(r.chapterId()), "Chapter");

        Question q = new Question();
        q.chapter = c;
        q.questionType = r.questionType();
        q.difficulty = r.difficulty();
        q.createdBy = actor;
        q.status = ContentStatus.DRAFT;
        q.sourceLabel = r.sourceLabel() == null || r.sourceLabel().isBlank() ? null : r.sourceLabel().trim();
        q.sourceYear = r.sourceYear();
        q = questions.saveAndFlush(q); // রিটার্ন ভ্যালু q-তে রাখুন

        QuestionVersion v = new QuestionVersion();
        v.question = q;
        v.versionNo = 1;
        v.languageCode = lang(r.languageCode());
        v.stem = r.stem().trim();
        v.marks = r.marks();
        if (r.finalAnswer() != null) {
            try { v.metadata = objectMapper.writeValueAsString(Map.of("finalAnswer", r.finalAnswer())); }
            catch (Exception ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid final answer"); }
        }
        v.createdBy = actor;
        v = qVersions.saveAndFlush(v); // রিটার্ন ভ্যালু v-তে রাখুন

        q.currentVersionId = v.getId();
        q = questions.saveAndFlush(q);
        syncQuestionLanguageState(q.id, v, ContentStatus.DRAFT, false);

        audit.record(actor, "CONTENT_CREATE", "QUESTION", q.id, null, Map.of("versionId", v.getId()));

        return detail(q, v);
    }


    @Transactional
    public QuestionVersionDetail addQuestionVersion(UUID qid, QuestionVersionRequest r, UUID actor) {
        Question q = or404(questions.findById(qid), "Question");
        String language = lang(r.languageCode());
        QuestionVersion sourceVersion = qVersions.findByQuestionIdAndLanguageCodeOrderByVersionNoDesc(qid, language)
                .stream().findFirst().orElse(null);
        int next = qVersions.countByQuestionIdAndLanguageCode(qid, language) + 1;
        QuestionVersion v = new QuestionVersion();
        v.question = q;
        v.versionNo = next;
        v.languageCode = language;
        v.stem = r.stem().trim();
        v.marks = r.marks();
        v.createdBy = actor;
        if (sourceVersion != null) v.metadata = sourceVersion.metadata;
        if (r.finalAnswer() != null) {
            try { v.metadata = objectMapper.writeValueAsString(Map.of("finalAnswer", r.finalAnswer())); }
            catch (Exception ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid final answer"); }
        }
        v = qVersions.saveAndFlush(v);
        final QuestionVersion savedVersion = v;

        // A same-language edit starts from a faithful copy of the prior version.
        // A new translation does not inherit text/options/media from another language.
        if (sourceVersion != null) {
            for (McqOption old : options.findAll().stream()
                    .filter(x -> x.getQuestionVersion() != null && Objects.equals(x.getQuestionVersion().getId(), sourceVersion.getId()))
                    .sorted(Comparator.comparingInt(x -> x.displayOrder)).toList()) {
                McqOption copy = new McqOption();
                copy.questionVersion = v;
                copy.optionKey = old.optionKey;
                copy.optionText = old.optionText;
                copy.correct = old.correct;
                copy.displayOrder = old.displayOrder;
                options.save(copy);
            }
            for (McqExplanation old : explanations.findAll().stream()
                    .filter(x -> x.getQuestionVersion() != null && Objects.equals(x.getQuestionVersion().getId(), sourceVersion.getId())).toList()) {
                McqExplanation copy = new McqExplanation();
                copy.questionVersion = v;
                copy.languageCode = old.languageCode;
                copy.explanation = old.explanation;
                explanations.save(copy);
            }
            for (var attachment : questionMedia.findByQuestionVersionIdOrderByDisplayOrderAsc(sourceVersion.getId())) {
                if (attachment.getMediaAsset() == null) continue;
                mediaAssets.findById(attachment.getMediaAsset().getId()).ifPresent(asset ->
                        questionMedia.save(new bd.hscsolution.media.QuestionMediaAttachment(
                                savedVersion, asset, attachment.displayOrder, attachment.attachmentRole)));
            }
        }

        q.currentVersionId = v.getId();
        questions.saveAndFlush(q);
        syncQuestionLanguageState(qid, v, ContentStatus.DRAFT, false);
        audit.record(actor, "CONTENT_EDIT", "QUESTION_VERSION", v.getId(), null,
                Map.of("questionId", qid, "versionNo", next, "language", language,
                        "copiedFromVersionId", sourceVersion == null ? "" : sourceVersion.getId().toString()));
        return versionDetail(v);
    }

    @Transactional
    public SolutionVersionDetail addSolutionVersion(UUID qid, SolutionVersionRequest r, UUID actor) {
        Question q = or404(questions.findById(qid), "Question");
        Solution solution = solutions.findByQuestionId(qid).orElseGet(() -> {
            Solution created = new Solution();
            created.question = q;
            created.createdBy = actor;
            return solutions.saveAndFlush(created);
        });

        String language = lang(r.languageCode());
        SolutionVersion sourceVersion = sVersions.findBySolutionIdAndLanguageCodeOrderByVersionNoDesc(solution.getId(), language)
                .stream().findFirst().orElse(null);
        int next = sVersions.countBySolutionIdAndLanguageCode(solution.getId(), language) + 1;

        SolutionVersion v = new SolutionVersion();
        v.solution = solution;
        v.versionNo = next;
        v.languageCode = language;
        v.summary = r.summary() == null && sourceVersion != null ? sourceVersion.summary : r.summary();
        v.metadata = sourceVersion == null ? "{}" : sourceVersion.metadata;
        if (r.finalAnswer() != null) {
            try {
                v.metadata = objectMapper.writeValueAsString(Map.of("finalAnswer", r.finalAnswer()));
            } catch (Exception ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid solution final answer");
            }
        }
        v.createdBy = actor;
        v = sVersions.saveAndFlush(v);

        List<SolutionStep> sourceSteps = sourceVersion == null ? List.of() : steps.findAll().stream()
                .filter(x -> x.getSolutionVersion() != null && Objects.equals(x.getSolutionVersion().getId(), sourceVersion.getId()))
                .sorted(Comparator.comparingInt(x -> x.stepNo)).toList();
        Map<Integer, SolutionStep> sourceByNo = new HashMap<>();
        for (SolutionStep sourceStep : sourceSteps) sourceByNo.put(sourceStep.stepNo, sourceStep);
        List<SolutionStepRequest> requestedSteps = r.steps() == null
                ? sourceSteps.stream().map(x -> new SolutionStepRequest(x.stepNo, x.title, x.body)).toList()
                : r.steps();
        Set<Integer> stepNumbers = new HashSet<>();
        for (SolutionStepRequest sr : requestedSteps) {
            if (sr.body() == null || sr.body().isBlank())
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solution step body is required");
            if (sr.stepNo() < 1 || !stepNumbers.add(sr.stepNo()))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Solution step numbers must be unique positive integers");
            SolutionStep copy = new SolutionStep();
            copy.solutionVersion = v;
            copy.stepNo = sr.stepNo();
            copy.title = sr.title();
            copy.body = sr.body().trim();
            SolutionStep sourceStep = sr.sourceStepId() == null ? sourceByNo.get(sr.stepNo())
                    : sourceSteps.stream().filter(x -> Objects.equals(x.getId(), sr.sourceStepId())).findFirst().orElse(null);
            if (sourceStep != null) copy.metadata = sourceStep.metadata;
            copy = steps.saveAndFlush(copy);
            if (sourceStep != null) {
                final SolutionStep savedCopy = copy;
                for (var attachment : stepMedia.findBySolutionStepIdOrderByDisplayOrderAsc(sourceStep.getId())) {
                    if (attachment.getMediaAsset() == null) continue;
                    mediaAssets.findById(attachment.getMediaAsset().getId()).ifPresent(asset ->
                            stepMedia.save(new bd.hscsolution.media.SolutionStepMediaAttachment(
                                    savedCopy, asset, attachment.displayOrder, attachment.attachmentRole)));
                }
            }
        }

        solution.currentVersionId = v.getId();
        if (solution.status == ContentStatus.PUBLISHED) solution.status = ContentStatus.DRAFT;
        solutions.saveAndFlush(solution);
        syncSolutionLanguageState(solution.getId(), v, ContentStatus.DRAFT, false);

        audit.record(actor, "CONTENT_EDIT", "SOLUTION_VERSION", v.getId(), null,
                Map.of("questionId", qid, "versionNo", next, "language", language,
                        "copiedFromVersionId", sourceVersion == null ? "" : sourceVersion.getId().toString()));
        return solutionVersionDetail(v);
    }

    @Transactional
    public QuestionVersionDetail addMcqOptions(UUID qid, UUID versionId, List<McqOptionRequest> rs, UUID actor) {
        QuestionVersion v = or404(qVersions.findById(versionId), "Question version");
        assertQuestionVersionEditable(qid, v);
        List<McqOption> existing = options.findAll().stream()
                .filter(x -> x.getQuestionVersion() != null && Objects.equals(x.getQuestionVersion().getId(), versionId)).toList();
        options.deleteAllInBatch(existing);
        List<McqOptionRequest> requestedOptions = rs == null ? List.of() : rs;
        if (v.getQuestion().questionType == QuestionType.MCQ
                && (requestedOptions.size() < 2 || requestedOptions.stream().noneMatch(McqOptionRequest::correct))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "An MCQ needs at least two options and one correct answer.");
        }
        Set<String> keys = new HashSet<>();
        Set<Integer> orders = new HashSet<>();
        for (McqOptionRequest r : requestedOptions) {
            if (r.optionKey() == null || r.optionKey().isBlank() || r.optionText() == null || r.optionText().isBlank())
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Each MCQ option needs a key and text");
            String key = r.optionKey().trim().toUpperCase(Locale.ROOT);
            if (!keys.add(key) || !orders.add(r.displayOrder()))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate MCQ option key or display order");
            McqOption o = new McqOption();
            o.questionVersion = v;
            o.optionKey = key;
            o.optionText = r.optionText().trim();
            o.correct = r.correct();
            o.displayOrder = r.displayOrder();
            options.save(o);
        }
        audit.record(actor, "CONTENT_EDIT", "MCQ_OPTIONS", versionId, null,
                Map.of("questionId", qid, "count", rs == null ? 0 : rs.size()));
        return versionDetail(v);
    }

    @Transactional
    public QuestionVersionDetail addMcqExplanation(UUID qid, UUID versionId, McqExplanationRequest r, UUID actor) {
        QuestionVersion v = or404(qVersions.findById(versionId), "Question version");
        assertQuestionVersionEditable(qid, v);
        String language = lang(r.languageCode());
        List<McqExplanation> existing = explanations.findAll().stream()
                .filter(x -> x.getQuestionVersion() != null && Objects.equals(x.getQuestionVersion().getId(), versionId)
                        && language.equalsIgnoreCase(x.languageCode)).toList();
        explanations.deleteAllInBatch(existing);
        if (r.explanation() != null && !r.explanation().isBlank()) {
            McqExplanation e = new McqExplanation();
            e.questionVersion = v;
            e.languageCode = language;
            e.explanation = r.explanation().trim();
            explanations.save(e);
        }
        audit.record(actor, "CONTENT_EDIT", "MCQ_EXPLANATION", versionId, null,
                Map.of("questionId", qid, "language", language));
        return versionDetail(v);
    }

    private void assertQuestionVersionEditable(UUID questionId, QuestionVersion version) {
        if (version.getQuestion() == null || !Objects.equals(version.getQuestion().getId(), questionId))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Version does not belong to question");
        boolean published = Boolean.TRUE.equals(db.queryForObject("""
                select exists(select 1 from question q where q.id=? and q.published_version_id=?)
                    or exists(select 1 from question_language_state where question_id=? and published_version_id=?)
                """, Boolean.class, questionId, version.getId(), questionId, version.getId()));
        if (published) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Published question versions are immutable. Create a draft version before editing MCQ content.");
    }

    @Transactional
    public QuestionDetail workflow(UUID qid, WorkflowRequest r, UUID actor) {
        Question q = or404(questions.findById(qid), "Question");
        transition(q.status, r.targetStatus());
        QuestionVersion activeVersion = q.currentVersionId == null ? null : qVersions.findById(q.currentVersionId).orElse(null);
        if (r.targetStatus() == ContentStatus.PUBLISHED) {
            if (activeVersion == null)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Question needs a current version before publishing");
            q.publishedVersionId = q.currentVersionId;
            q.status = ContentStatus.PUBLISHED;
            int publishedLanguages = db.update("update question_language_state set published_version_id=current_version_id,status='PUBLISHED',updated_at=now() where question_id=? and current_version_id is not null and status='APPROVED'", qid);
            if (publishedLanguages == 0) syncQuestionLanguageState(qid, activeVersion, ContentStatus.PUBLISHED, true);
        } else {
            q.status = r.targetStatus();
            if (activeVersion != null) syncQuestionLanguageState(qid, activeVersion, r.targetStatus(), false);
            db.update("update question_language_state set status=?,updated_at=now() where question_id=? and current_version_id is not null and (published_version_id is null or current_version_id<>published_version_id) and status<>'ARCHIVED'",
                    r.targetStatus().name(), qid);
        }
        questions.save(q);
        audit.record(actor, "CONTENT_" + r.targetStatus(), "QUESTION", qid, null, Map.of("status", q.status.name(), "note", r.note() == null ? "" : r.note()));
        QuestionVersion v = q.currentVersionId == null ? null : qVersions.findById(q.currentVersionId).orElse(null);
        return detail(q, v);
    }

    @Transactional
    public SolutionDetail solutionWorkflow(UUID qid, WorkflowRequest r, UUID actor) {
        Solution s = or404(solutions.findByQuestionId(qid), "Solution");
        transition(s.status, r.targetStatus());
        if (r.targetStatus() == ContentStatus.PUBLISHED && s.currentVersionId == null)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Solution needs a current version before publishing");
        SolutionVersion activeVersion = s.currentVersionId == null ? null : sVersions.findById(s.currentVersionId).orElse(null);
        if (r.targetStatus() == ContentStatus.PUBLISHED) {
            int publishedLanguages = db.update("update solution_language_state set published_version_id=current_version_id,status='PUBLISHED',updated_at=now() where solution_id=? and current_version_id is not null and status='APPROVED'", s.getId());
            if (publishedLanguages == 0 && activeVersion != null) {
                syncSolutionLanguageState(s.getId(), activeVersion, ContentStatus.PUBLISHED, true);
            }
            // The legacy single pointer must reference an actually published language
            // version, not blindly the root current pointer (which may be another
            // language's draft when multiple language workflows are in progress).
            UUID primaryPublishedVersion = db.query("""
                    select coalesce(published_version_id,
                                    case when status='PUBLISHED' then current_version_id end)
                    from solution_language_state
                    where solution_id=?
                      and (published_version_id is not null or (status='PUBLISHED' and current_version_id is not null))
                    order by case when language_code='bn' then 0 when language_code='en' then 1 else 2 end,
                             language_code
                    limit 1
                    """,
                    rs -> rs.next() ? rs.getObject(1, UUID.class) : null, s.getId());
            if (primaryPublishedVersion != null) s.publishedVersionId = primaryPublishedVersion;
            else if (activeVersion != null) s.publishedVersionId = activeVersion.getId();
        } else {
            if (activeVersion != null) syncSolutionLanguageState(s.getId(), activeVersion, r.targetStatus(), false);
            db.update("update solution_language_state set status=?,updated_at=now() where solution_id=? and current_version_id is not null and (published_version_id is null or current_version_id<>published_version_id) and status<>'ARCHIVED'",
                    r.targetStatus().name(), s.getId());
        }
        s.status = r.targetStatus();
        solutions.save(s);
        audit.record(actor, "CONTENT_" + r.targetStatus(), "SOLUTION", s.id, null, Map.of("status", s.status.name()));
        return solutionDetail(s, s.currentVersionId == null ? null : sVersions.findById(s.currentVersionId).orElse(null));
    }

    @Transactional(readOnly = true)
    public Page<PublicCatalogDtos.SubjectItem> publicSubjects(int page, int size) {
        return subjects.findByActiveTrueOrderByDisplayOrderAsc(pageable(page, size))
                .map(s -> new PublicCatalogDtos.SubjectItem(s.getId(), s.code, s.name, s.displayOrder));
    }

    @Transactional(readOnly = true)
    public Page<PublicCatalogDtos.PaperItem> publicPapers(UUID subjectId, int page, int size) {
        if (!subjects.existsById(subjectId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Subject not found");
        return papers.findBySubjectIdOrderByDisplayOrderAsc(subjectId, pageable(page, size))
                .map(p -> new PublicCatalogDtos.PaperItem(
                        p.getId(), p.getSubject().getId(), p.getSubject().getCode(),
                        p.code, p.name, p.paperNumber, p.displayOrder, p.coverMediaAssetId));
    }

    @Transactional(readOnly = true)
    public Page<PublicCatalogDtos.BookItem> publicBooks(UUID subjectId, UUID paperId, int page, int size) {
        if (!subjects.existsById(subjectId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Subject not found");
        Page<Book> result;
        if (paperId != null) {
            Paper selectedPaper = or404(papers.findById(paperId), "Paper");
            if (!selectedPaper.getSubject().getId().equals(subjectId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Paper does not belong to subject");
            result = books.findVisibleForSubjectPaper(subjectId, paperId, pageable(page, size));
        } else result = books.findBySubjectIdAndActiveTrueOrderByTitleAsc(subjectId, pageable(page, size));
        return result.map(b -> new PublicCatalogDtos.BookItem(b.getId(), b.getSubject().getId(), b.paperId, b.title, b.titleEn, b.titleBn, b.publisher, b.isbn, b.coverMediaAssetId));
    }

    public Page<PublicCatalogDtos.BookItem> publicBooks(UUID subjectId, int page, int size) { return publicBooks(subjectId, null, page, size); }

    @Transactional(readOnly = true)
    public Page<PublicCatalogDtos.EditionItem> publicBookEditions(UUID bookId, int page, int size) {
        if (!books.existsById(bookId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Book not found");
        return editions.findByBookIdOrderByPublicationYearDescEditionLabelAsc(bookId, pageable(page, size))
                .map(e -> new PublicCatalogDtos.EditionItem(
                        e.getId(), e.getBook().getId(), e.editionLabel, e.publicationYear));
    }

    @Transactional(readOnly = true)
    public Page<PublicCatalogDtos.ChapterItem> publicChapters(UUID paperId, int page, int size) {
        if (!papers.existsById(paperId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Paper not found");
        return chapters.findByPaperIdAndActiveTrueOrderByDisplayOrderAsc(paperId, pageable(page, size))
                .map(c -> new PublicCatalogDtos.ChapterItem(
                        c.getId(), c.getPaper().getId(), c.getPaper().getCode(),
                        c.code, c.title, c.titleEn, c.titleBn, c.displayOrder, c.coverMediaAssetId));
    }

    @Transactional(readOnly = true)
    public Page<PublicCatalogDtos.TopicItem> publicTopics(UUID chapterId, int page, int size) {
        if (!chapters.existsById(chapterId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Chapter not found");
        return topics.findByChapterIdAndActiveTrueOrderByDisplayOrderAsc(chapterId, pageable(page, size))
                .map(t -> new PublicCatalogDtos.TopicItem(
                        t.getId(), t.getChapter().getId(), t.code, t.title, t.displayOrder));
    }

    @Transactional(readOnly = true)
    public Page<PublicCatalogDtos.PublishedQuestionItem> publicQuestions(
            UUID chapterId, QuestionType type, Difficulty difficulty,
            java.math.BigDecimal minMarks, java.math.BigDecimal maxMarks, int page, int size) {
        if (!chapters.existsById(chapterId))
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Chapter not found");
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("id").ascending());
        return questions.searchPublished(chapterId, ContentStatus.PUBLISHED, type, difficulty, minMarks, maxMarks, pageable)
                .map(q -> {
                    QuestionVersion pv = q.publishedVersionId == null
                            ? null : qVersions.findById(q.publishedVersionId).orElse(null);
                    return new PublicCatalogDtos.PublishedQuestionItem(
                            q.getId(), q.getChapter().getId(), q.getChapter().getCode(),
                            q.questionType, q.difficulty,
                            pv == null ? null : pv.marks,
                            q.publishedVersionId,
                            q.sourceLabel,
                            q.sourceYear,
                            pv == null || pv.stem == null ? null : (pv.stem.length() > 320 ? pv.stem.substring(0, 320) + "…" : pv.stem),
                            questionNumberLabel(q.getId()));
                });
    }

    private String questionNumberLabel(UUID questionId) {
        List<String> labels = db.query("""
                select ci.number_label
                from content_item ci join content_block cb on cb.id=ci.block_id
                where ci.question_id=? and cb.status='PUBLISHED'
                  and nullif(btrim(ci.number_label),'') is not null
                order by cb.display_order, ci.display_order limit 1
                """, (rs, row) -> rs.getString(1), questionId);
        return labels.isEmpty() ? null : labels.get(0);
    }

    private Pageable pageable(int page, int size) {
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
    }

    public Page<QuestionSummary> questions(UUID chapterId, boolean publishedOnly, QuestionType type, Difficulty difficulty, java.math.BigDecimal minMarks, java.math.BigDecimal maxMarks, int page, int size) {
        Pageable p = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by("id").ascending());
        return questions.search(chapterId, publishedOnly, ContentStatus.PUBLISHED, type, difficulty, minMarks, maxMarks, p)
                .map(q -> {
                    UUID versionId = q.currentVersionId != null ? q.currentVersionId : q.publishedVersionId;
                    QuestionVersion version = versionId == null ? null : qVersions.findById(versionId).orElse(null);
                    boolean hasSolution = solutions.findByQuestionId(q.getId()).isPresent();
                    return new QuestionSummary(q.getId(), q.getChapter().getId(), q.getChapter().getCode(),
                            q.questionType, q.difficulty, q.status, q.currentVersionId,
                            version == null ? null : version.languageCode,
                            version == null ? null : (version.stem == null ? null
                                    : version.stem.length() > 800 ? version.stem.substring(0, 800) + "…" : version.stem),
                            version == null ? null : version.marks,
                            version == null ? null : version.versionNo,
                            hasSolution);
                });
    }

    @Transactional(readOnly = true)
    public QuestionDetail publicDetail(UUID id, String language) {
        Question q = or404(questions.findById(id), "Question");
        if (q.status == ContentStatus.ARCHIVED)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Published question not found");
        String targetLang = lang(language);

        // 1) Preferred language from language_state
        UUID publishedVersionId = db.query(
                "select published_version_id from question_language_state where question_id=? and language_code=? and published_version_id is not null",
                rs -> rs.next() ? rs.getObject(1, UUID.class) : null, id, targetLang);

        // 2) Legacy pointer only when language matches preferred
        if (publishedVersionId == null && q.publishedVersionId != null) {
            QuestionVersion legacy = qVersions.findById(q.publishedVersionId).orElse(null);
            if (legacy != null && targetLang.equalsIgnoreCase(legacy.languageCode))
                publishedVersionId = legacy.getId();
        }

        // 3) Fallback: any published language_state (prefer en then bn)
        if (publishedVersionId == null) {
            publishedVersionId = db.query(
                    """
                    select published_version_id from question_language_state
                    where question_id=? and published_version_id is not null
                    order by case when language_code='en' then 0 when language_code='bn' then 1 else 2 end, language_code
                    limit 1
                    """,
                    rs -> rs.next() ? rs.getObject(1, UUID.class) : null, id);
        }

        // 4) Fallback: legacy published_version_id regardless of language
        if (publishedVersionId == null && q.publishedVersionId != null) {
            publishedVersionId = q.publishedVersionId;
        }

        QuestionVersion v = publishedVersionId == null ? null : qVersions.findById(publishedVersionId).orElse(null);
        if (v == null)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Published language version not found");
        // Client shows "version not uploaded" when v.languageCode != requested language
        return detail(q, v, v.languageCode);
    }

    private QuestionDetail detail(Question q, QuestionVersion v) {
        return detail(q, v, v == null ? null : v.languageCode);
    }

    private QuestionDetail detail(Question q, QuestionVersion v, String language) {
        return new QuestionDetail(
                q.getId(), q.getChapter().getId(), q.getChapter().getCode(), null,
                q.questionType, q.difficulty, q.status,
                v == null ? null : versionDetail(v),
                solutions.findByQuestionId(q.getId()).map(s -> {
                    UUID versionId = null;
                    if (language != null) {
                        versionId = db.query("select published_version_id from solution_language_state where solution_id=? and language_code=? and published_version_id is not null",
                                rs -> rs.next() ? rs.getObject(1, UUID.class) : null, s.getId(), language);
                        // Repair legacy/incomplete language-state rows only when the state itself
                        // is PUBLISHED; never infer publication from a DRAFT current pointer.
                        if (versionId == null) {
                            versionId = db.query("select current_version_id from solution_language_state where solution_id=? and language_code=? and status='PUBLISHED' and current_version_id is not null",
                                    rs -> rs.next() ? rs.getObject(1, UUID.class) : null, s.getId(), language);
                        }
                    }
                    // A question may fall back to another published language when the requested
                    // translation is unavailable. Resolve the solution using the same policy:
                    // exact language first, then any published language (EN, BN, then others).
                    // Never fall back to a draft/current pointer.
                    if (versionId == null) {
                        // Some migrated/legacy rows are marked PUBLISHED but have a NULL
                        // published_version_id while current_version_id still points at the
                        // version that was approved and published. Use that pointer only when
                        // the language-state row itself is PUBLISHED; never expose a draft.
                        versionId = db.query("""
                                select coalesce(sls.published_version_id,
                                                case when sls.status='PUBLISHED' then sls.current_version_id end)
                                from solution_language_state sls
                                where sls.solution_id=?
                                  and (sls.published_version_id is not null
                                       or (sls.status='PUBLISHED' and sls.current_version_id is not null))
                                order by case when sls.language_code=? then 0
                                              when sls.language_code='en' then 1
                                              when sls.language_code='bn' then 2
                                              else 3 end,
                                         sls.language_code
                                limit 1
                                """,
                                rs -> rs.next() ? rs.getObject(1, UUID.class) : null,
                                s.getId(), language == null ? "" : language);
                    }
                    // Legacy published pointer is also a valid language fallback. It is
                    // explicitly a published pointer, not a draft.
                    if (versionId == null && s.publishedVersionId != null) {
                        versionId = s.publishedVersionId;
                    }
                    // Legacy root rows can be explicitly PUBLISHED while the legacy
                    // published pointer is absent. In that case current_version_id is
                    // safe to use because the root status itself is the publication gate.
                    if (versionId == null && s.status == ContentStatus.PUBLISHED && s.currentVersionId != null) {
                        Boolean hasLanguageState = db.queryForObject(
                                "select exists(select 1 from solution_language_state where solution_id=?)",
                                Boolean.class, s.getId());
                        if (!Boolean.TRUE.equals(hasLanguageState)) versionId = s.currentVersionId;
                    }
                    return solutionDetail(s, versionId == null ? null : sVersions.findById(versionId).orElse(null));
                }).orElse(null),
                q.publishedVersionId
        );
    }

    private void syncQuestionLanguageState(UUID questionId, QuestionVersion version, ContentStatus status, boolean publish) {
        db.update("""
            insert into question_language_state(question_id,language_code,current_version_id,published_version_id,status,updated_at)
            values(?,?,?,?,?,now())
            on conflict(question_id,language_code) do update set
              current_version_id=excluded.current_version_id,
              published_version_id=case when excluded.status='PUBLISHED' then excluded.published_version_id
                                        else question_language_state.published_version_id end,
              status=excluded.status,
              updated_at=now()
            """, questionId, version.languageCode, version.getId(), publish ? version.getId() : null, status.name());
    }

    private void syncSolutionLanguageState(UUID solutionId, SolutionVersion version, ContentStatus status, boolean publish) {
        db.update("""
            insert into solution_language_state(solution_id,language_code,current_version_id,published_version_id,status,updated_at)
            values(?,?,?,?,?,now())
            on conflict(solution_id,language_code) do update set
              current_version_id=excluded.current_version_id,
              published_version_id=case when excluded.status='PUBLISHED' then excluded.published_version_id
                                        else solution_language_state.published_version_id end,
              status=excluded.status,
              updated_at=now()
            """, solutionId, version.languageCode, version.getId(), publish ? version.getId() : null, status.name());
    }

    private QuestionVersionDetail versionDetail(QuestionVersion v) {
        List<McqOptionDto> os = options.findAll().stream()
                .filter(x -> x.getQuestionVersion() != null && Objects.equals(x.getQuestionVersion().getId(), v.getId()))
                .sorted(Comparator.comparingInt(x -> x.displayOrder))
                .map(x -> new McqOptionDto(x.getId(), x.optionKey, x.optionText, x.correct, x.displayOrder))
                .toList();

        List<McqExplanationDto> es = explanations.findAll().stream()
                .filter(x -> x.getQuestionVersion() != null && Objects.equals(x.getQuestionVersion().getId(), v.getId()))
                .map(x -> new McqExplanationDto(x.getId(), x.languageCode, x.explanation))
                .toList();

        var media = questionMedia.findByQuestionVersionIdOrderByDisplayOrderAsc(v.getId()).stream()
                .map(a -> a.getMediaAsset() == null ? null : mediaAssets.findById(a.getMediaAsset().getId()).map(x -> new bd.hscsolution.media.MediaDtos.MediaAssetResponse(
                        x.getId(), a.attachmentRole, a.displayOrder, x.caption, x.altText,
                        x.getWidth() == null ? 0 : x.getWidth(), x.getHeight() == null ? 0 : x.getHeight(),
                        x.getByteSize(), x.getMimeType(), x.getChecksumSha256(),
                        x.getLifecycleState() != null ? x.getLifecycleState().name() : "PENDING",
                        ServletUriComponentsBuilder.fromCurrentContextPath().path("/api/v1/media/").path(x.getId().toString()).toUriString(),
                        mediaAssets.questionUsage(x.getId()) + mediaAssets.stepUsage(x.getId()))).orElse(null))
                .filter(Objects::nonNull).toList();

        return new QuestionVersionDetail(v.getId(), v.versionNo, v.languageCode, v.stem, v.marks, finalAnswer(v.metadata), v.lockVersion, os, es, media);
    }


    private SolutionDetail solutionDetail(Solution s, SolutionVersion v) {
        return new SolutionDetail(
                s.getId(),
                s.status,
                s.currentVersionId,
                v == null ? null : solutionVersionDetail(v),
                s.publishedVersionId
        );
    }

    private SolutionVersionDetail solutionVersionDetail(SolutionVersion v) {
        List<SolutionStepDto> ss = steps.findAll().stream()
                .filter(x -> x.getSolutionVersion() != null && Objects.equals(x.getSolutionVersion().getId(), v.getId()))
                .sorted(Comparator.comparingInt(x -> x.stepNo))
                .map(x -> {
                    var media = stepMedia.findBySolutionStepIdOrderByDisplayOrderAsc(x.getId()).stream()
                            .map(a -> a.getMediaAsset() == null ? null : mediaAssets.findById(a.getMediaAsset().getId())
                                    .map(m -> new bd.hscsolution.media.MediaDtos.MediaAssetResponse(
                                            m.getId(),
                                            a.attachmentRole,
                                            a.displayOrder,
                                            m.caption,
                                            m.altText,
                                            m.getWidth() == null ? 0 : m.getWidth(),
                                            m.getHeight() == null ? 0 : m.getHeight(),
                                            m.getByteSize(),
                                            m.getMimeType(),
                                            m.getChecksumSha256(),
                                            m.lifecycleState != null ? m.lifecycleState.name() : null, // <-- এখানে সমাধান করা হয়েছে
                                            "/api/v1/media/" + m.getId(),
                                            mediaAssets.questionUsage(m.getId()) + mediaAssets.stepUsage(m.getId())))
                                    .orElse(null))
                            .filter(Objects::nonNull)
                            .toList();
                    return new SolutionStepDto(x.getId(), x.stepNo, x.title, x.body, media);
                })
                .toList();
        return new SolutionVersionDetail(v.getId(), v.versionNo, v.languageCode, v.summary, finalAnswer(v.metadata), v.lockVersion, ss);
    }


    private String finalAnswer(String metadata) {
        if (metadata == null || metadata.isBlank()) return null;
        try {
            var node = objectMapper.readTree(metadata);
            var answer = node.get("finalAnswer");
            return answer == null || answer.isNull() ? null : answer.asText();
        } catch (Exception ignored) {
            return null;
        }
    }


    private void transition(ContentStatus from, ContentStatus to) {
        boolean ok = switch (from) {
            case DRAFT -> to == ContentStatus.SUBMITTED || to == ContentStatus.ARCHIVED;
            case SUBMITTED -> to == ContentStatus.CHANGES_REQUESTED || to == ContentStatus.APPROVED;
            case CHANGES_REQUESTED -> to == ContentStatus.SUBMITTED || to == ContentStatus.ARCHIVED;
            case APPROVED -> to == ContentStatus.PUBLISHED || to == ContentStatus.CHANGES_REQUESTED;
            case PUBLISHED -> to == ContentStatus.ARCHIVED;
            case ARCHIVED -> false;
        };
        if (!ok)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Invalid workflow transition: " + from + " -> " + to);
    }

    private String norm(String s) {
        if (s == null || s.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Code/name is required");
        return s.trim().toUpperCase(Locale.ROOT);
    }

    private String lang(String s) {
        String language = s == null || s.isBlank() ? "bn" : s.trim().toLowerCase(Locale.ROOT);
        if (!Set.of("bn", "en").contains(language))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "languageCode must be bn or en");
        return language;
    }

    private PaperResponse to(Paper p) {
        return new PaperResponse(p.getId(), p.getSubject().getId(), p.getSubject().getCode(), p.code, p.name, p.paperNumber, p.displayOrder, p.coverMediaAssetId);
    }
}