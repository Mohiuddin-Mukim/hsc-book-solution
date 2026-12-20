package bd.hscsolution.content;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import bd.hscsolution.media.MediaService;
import bd.hscsolution.media.MediaDtos;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.*;

@Service
public class BlockContentService {
    private static final Set<String> BLOCK_TYPES = Set.of("STUDENTS_WORK", "WORKED_EXAMPLE", "EXAMPLE", "THEORY_MCQ", "MCQ", "CQ", "SHORT_QUESTION", "EXERCISE", "QUESTION_GROUP", "TOPIC_GROUP", "INSTRUCTION", "PASSAGE", "CUSTOM");
    private static final Set<String> NODE_TYPES = Set.of("GROUP", "TOPIC", "QUESTION", "INSTRUCTION", "PASSAGE", "MEDIA");
    private static final int MAX_DEPTH = 12, MAX_ITEMS = 5000;
    private final JdbcTemplate db;
    private final ObjectMapper mapper;
    private final MediaService media;

    public BlockContentService(JdbcTemplate db, ObjectMapper mapper, MediaService media) {
        this.db = db;
        this.mapper = mapper;
        this.media = media;
    }

    public List<Map<String, Object>> chapterTree(UUID chapterId) {
        if (!exists("select exists(select 1 from chapter where id=? and is_active=true)", chapterId))
            throw notFound("Chapter not found");
        List<Map<String, Object>> blocks = db.query("select id,chapter_id,external_id,block_type,title,number_label,display_order,metadata,status,created_by,created_at,updated_at from content_block where chapter_id=? and status<>'ARCHIVED' order by display_order,id", (rs, n) -> {
            Map<String, Object> b = new LinkedHashMap<>();
            UUID id = rs.getObject("id", UUID.class);
            b.put("id", id);
            b.put("chapterId", rs.getObject("chapter_id"));
            b.put("externalId", rs.getString("external_id"));
            b.put("blockType", rs.getString("block_type"));
            b.put("title", rs.getString("title"));
            b.put("numberLabel", rs.getString("number_label"));
            b.put("displayOrder", rs.getInt("display_order"));
            b.put("metadata", readJson(rs.getString("metadata")));
            b.put("status", rs.getString("status"));
            b.put("createdBy", rs.getObject("created_by"));
            b.put("createdAt", rs.getObject("created_at"));
            b.put("updatedAt", rs.getObject("updated_at"));
            b.put("items", items(id));
            return b;
        }, chapterId);
        return blocks;
    }

    private List<Map<String, Object>> items(UUID blockId) {
        List<Map<String, Object>> all = db.query("select id,parent_item_id,node_type,external_id,title,number_label,display_order,metadata,question_id from content_item where block_id=? order by display_order,id", (rs, n) -> {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("id", rs.getObject("id"));
            x.put("parentItemId", rs.getObject("parent_item_id"));
            x.put("nodeType", rs.getString("node_type"));
            x.put("externalId", rs.getString("external_id"));
            x.put("title", rs.getString("title"));
            x.put("numberLabel", rs.getString("number_label"));
            x.put("displayOrder", rs.getInt("display_order"));
            x.put("metadata", readJson(rs.getString("metadata")));
            x.put("questionId", rs.getObject("question_id"));
            return x;
        }, blockId);
        Map<UUID, Map<String, Object>> byId = new LinkedHashMap<>();
        for (Map<String, Object> x : all) {
            x.put("children", new ArrayList<>());
            byId.put((UUID) x.get("id"), x);
        }
        List<Map<String, Object>> roots = new ArrayList<>();
        for (Map<String, Object> x : all) {
            UUID parent = (UUID) x.get("parentItemId");
            if (parent == null) roots.add(x);
            else if (byId.containsKey(parent)) ((List<Map<String, Object>>) byId.get(parent).get("children")).add(x);
        }
        return roots;
    }

    @Transactional
    public UUID createBlock(UUID chapterId, JsonNode body, UUID actor) {
        if (!exists("select exists(select 1 from chapter where id=? and is_active=true)", chapterId))
            throw notFound("Active chapter not found");
        String type = text(body, "blockType", true);
        if (!BLOCK_TYPES.contains(type)) throw bad("Unsupported blockType: " + type);
        int displayOrder = integer(body, "displayOrder", 0);
        if (displayOrder < 0) throw bad("displayOrder must be non-negative");
        String numberLabel = text(body, "numberLabel", false);
        if (numberLabel != null && numberLabel.length() > 120) throw bad("numberLabel cannot exceed 120 characters");
        UUID id = UUID.randomUUID();
        db.update("insert into content_block(id,chapter_id,external_id,block_type,title,number_label,display_order,metadata,status,created_by) values(?,?,?,?,?,?,?,?::jsonb,'DRAFT',?)", id, chapterId, text(body, "externalId", false), type, text(body, "title", false), numberLabel, displayOrder, json(body.path("metadata")), actor);
        return id;
    }

    @Transactional
    public UUID createItem(UUID blockId, JsonNode body) {
        if (!exists("select exists(select 1 from content_block where id=? and status in ('DRAFT','CHANGES_REQUESTED'))", blockId))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Items can only be added to draft or changes-requested blocks");
        String type = text(body, "nodeType", true);
        if (!NODE_TYPES.contains(type)) throw bad("Unsupported nodeType: " + type);
        int displayOrder = integer(body, "displayOrder", 0);
        if (displayOrder < 0) throw bad("displayOrder must be non-negative");
        String numberLabel = text(body, "numberLabel", false);
        if (numberLabel != null && numberLabel.length() > 120) throw bad("numberLabel cannot exceed 120 characters");
        Integer itemCount = db.queryForObject("select count(*) from content_item where block_id=?", Integer.class, blockId);
        if (itemCount != null && itemCount >= MAX_ITEMS) throw bad("Block item limit exceeded");
        UUID parent = uuid(body.path("parentItemId"));
        if (parent != null && !exists("select exists(select 1 from content_item where id=? and block_id=?)", parent, blockId))
            throw bad("parentItemId must belong to this block");
        if (parent != null) {
            Integer parentDepth = db.queryForObject("with recursive ancestors(id,parent_item_id,depth) as (select id,parent_item_id,1 from content_item where id=? union all select p.id,p.parent_item_id,a.depth+1 from content_item p join ancestors a on p.id=a.parent_item_id) select coalesce(max(depth),0) from ancestors", Integer.class, parent);
            if (parentDepth != null && parentDepth + 1 > MAX_DEPTH)
                throw bad("Maximum content nesting depth is " + MAX_DEPTH);
        }
        UUID question = uuid(body.path("questionId"));
        if (type.equals("QUESTION") != (question != null))
            throw bad("QUESTION items require questionId; other node types must not set it");
        if (question != null && !exists("select exists(select 1 from question q join content_block b on b.id=? join chapter c on c.id=b.chapter_id where q.id=? and q.chapter_id=c.id)", blockId, question))
            throw bad("Question must exist and belong to the same chapter as this block");
        UUID id = UUID.randomUUID();
        db.update("insert into content_item(id,block_id,parent_item_id,node_type,external_id,title,number_label,display_order,metadata,question_id) values(?,?,?,?,?,?,?,?,?::jsonb,?)", id, blockId, parent, type, text(body, "externalId", false), text(body, "title", false), numberLabel, displayOrder, json(body.path("metadata")), question);
        return id;
    }

    @Transactional
    public void updateBlock(UUID blockId, JsonNode body) {
        String type = text(body, "blockType", true);
        if (!BLOCK_TYPES.contains(type)) throw bad("Unsupported blockType: " + type);
        int n = db.update("update content_block set block_type=?,title=?,number_label=?,metadata=?::jsonb,updated_at=now() where id=? and status in ('DRAFT','CHANGES_REQUESTED')", type, text(body, "title", false), text(body, "numberLabel", false), json(body.path("metadata")), blockId);
        if (n == 0) throw new ResponseStatusException(HttpStatus.CONFLICT, "Only draft or changes-requested blocks can be edited; create a new revision for published content");
    }

    @Transactional
    public void reorderItems(UUID blockId, UUID parentId, List<UUID> values) {
        if (!exists("select exists(select 1 from content_block where id=? and status in ('DRAFT','CHANGES_REQUESTED'))", blockId))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only draft or changes-requested blocks can be reordered");
        if (values == null) throw bad("itemIds are required");
        List<UUID> current = db.query("select id from content_item where block_id=? and parent_item_id is not distinct from ? order by display_order,id", (rs, n) -> rs.getObject(1, UUID.class), blockId, parentId);
        if (values.size() != current.size() || new HashSet<>(values).size() != values.size() || !new HashSet<>(values).equals(new HashSet<>(current)))
            throw bad("Reorder must include every sibling item exactly once");
        for (int i = 0; i < values.size(); i++)
            db.update("update content_item set display_order=?,updated_at=now() where id=? and block_id=?", i, values.get(i), blockId);
    }

    @Transactional
    public void reorderBlocks(UUID chapterId, List<UUID> values) {
        if (exists("select exists(select 1 from content_block where chapter_id=? and status not in ('DRAFT','CHANGES_REQUESTED','ARCHIVED'))", chapterId))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Chapter block order is locked while any block is submitted, approved or published");
        if (values == null) throw bad("blockIds are required");
        List<UUID> current = db.query("select id from content_block where chapter_id=? and status<>'ARCHIVED' order by display_order,id", (rs, n) -> rs.getObject(1, UUID.class), chapterId);
        if (values.size() != current.size() || new HashSet<>(values).size() != values.size() || !new HashSet<>(values).equals(new HashSet<>(current)))
            throw bad("Reorder must include every active block exactly once");
        for (int i = 0; i < values.size(); i++)
            db.update("update content_block set display_order=?,updated_at=now() where id=? and chapter_id=?", i, values.get(i), chapterId);
    }

    public Map<String, Object> validatePackage(JsonNode root, UUID pathChapter) {
        return validatePackage(root, pathChapter, false);
    }

    private Map<String, Object> validatePackage(JsonNode root, UUID pathChapter, boolean mediaBytesProvided) {
        List<Map<String, Object>> errors = new ArrayList<>(), warnings = new ArrayList<>();
        if (!root.isObject()) errors.add(issue("$", "ROOT_OBJECT_REQUIRED", "Package root must be an object"));
        checkAllowed(root, Set.of("schemaVersion", "packageType", "bookId", "paperId", "chapterId", "book", "paper", "chapter", "mediaManifest", "blocks", "metadata"), "$", errors);
        checkAllowed(root.path("book"), Set.of("id", "externalId", "code", "name", "title", "titleEn", "titleBn"), "book", errors);
        checkAllowed(root.path("paper"), Set.of("id", "externalId", "code", "name", "title"), "paper", errors);
        checkAllowed(root.path("chapter"), Set.of("id", "externalId", "code", "name", "title", "titleEn", "titleBn"), "chapter", errors);
        if (root.has("metadata") && !root.path("metadata").isObject())
            errors.add(issue("metadata", "OBJECT_REQUIRED", "metadata must be an object"));
        JsonNode bookRef = root.path("book");
        if (bookRef.path("titleEn").asText("").length() > 240 || bookRef.path("titleBn").asText("").length() > 240)
            errors.add(issue("book", "LOCALIZED_TITLE_TOO_LONG", "Book localized titles cannot exceed 240 characters"));
        JsonNode chapterRef = root.path("chapter");
        if (chapterRef.path("titleEn").asText("").length() > 200 || chapterRef.path("titleBn").asText("").length() > 200)
            errors.add(issue("chapter", "LOCALIZED_TITLE_TOO_LONG", "Chapter localized titles cannot exceed 200 characters"));
        if (!"2.0".equals(root.path("schemaVersion").asText()))
            errors.add(issue("schemaVersion", "UNSUPPORTED_SCHEMA", "schemaVersion must be 2.0"));
        if (!"HSC_CHAPTER_PACKAGE".equals(root.path("packageType").asText()))
            errors.add(issue("packageType", "INVALID_PACKAGE_TYPE", "packageType must be HSC_CHAPTER_PACKAGE"));
        if (root.hasNonNull("chapterId") && uuid(root.path("chapterId")) == null)
            errors.add(issue("chapterId", "INVALID_CHAPTER_UUID", "chapterId must be a UUID"));
        if (root.path("chapter").hasNonNull("id") && uuid(root.path("chapter").path("id")) == null)
            errors.add(issue("chapter.id", "INVALID_CHAPTER_UUID", "chapter.id must be a UUID"));
        UUID suppliedBookId = uuid(root.path("bookId"));
        if (root.hasNonNull("bookId") && suppliedBookId == null)
            errors.add(issue("bookId", "INVALID_BOOK_UUID", "bookId must be a UUID"));
        if (root.path("book").hasNonNull("id") && uuid(root.path("book").path("id")) == null)
            errors.add(issue("book.id", "INVALID_BOOK_UUID", "book.id must be a UUID"));
        if ((!root.path("book").path("titleEn").asText("").isBlank() || !root.path("book").path("titleBn").asText("").isBlank())
                && suppliedBookId == null && uuid(root.path("book").path("id")) == null)
            errors.add(issue("book.id", "BOOK_ID_REQUIRED_FOR_LOCALIZATION", "Provide bookId or book.id to save bilingual book titles"));
        UUID packageChapter = uuid(root.path("chapterId"));
        if (packageChapter == null) packageChapter = uuid(root.path("chapter").path("id"));
        UUID chapter = pathChapter != null ? pathChapter : packageChapter;
        if (pathChapter != null && packageChapter != null && !pathChapter.equals(packageChapter))
            errors.add(issue("chapterId", "CHAPTER_REFERENCE_MISMATCH", "Package chapterId does not match the selected chapter"));
        UUID chapterObjectId = uuid(root.path("chapter").path("id"));
        if (chapter != null && chapterObjectId != null && !chapter.equals(chapterObjectId))
            errors.add(issue("chapter.id", "CHAPTER_REFERENCE_MISMATCH", "chapter.id does not match the selected chapter"));
        UUID bookObjectId = uuid(root.path("book").path("id"));
        if (suppliedBookId != null && bookObjectId != null && !suppliedBookId.equals(bookObjectId))
            errors.add(issue("book.id", "BOOK_REFERENCE_MISMATCH", "book.id and bookId must refer to the same book"));
        if (chapter == null || !exists("select exists(select 1 from chapter where id=? and is_active=true)", chapter))
            errors.add(issue("chapterId", "CHAPTER_NOT_FOUND", "A valid active chapterId is required"));
        else {
            List<Map<String, Object>> refs = db.query("select c.code chapter_code,p.id paper_id,p.code paper_code,p.subject_id from chapter c join paper p on p.id=c.paper_id where c.id=?", (rs, n) -> Map.of("chapterCode", rs.getString(1), "paperId", rs.getObject(2), "paperCode", rs.getString(3), "subjectId", rs.getObject(4)), chapter);
            if (!refs.isEmpty()) {
                String code = root.path("chapter").path("code").asText("");
                if (!code.isBlank() && !code.equalsIgnoreCase(String.valueOf(refs.get(0).get("chapterCode"))))
                    errors.add(issue("chapter.code", "CHAPTER_CODE_MISMATCH", "Package chapter code does not match selected chapter"));
                UUID paper = uuid(root.path("paperId"));
                if (paper == null) paper = uuid(root.path("paper").path("id"));
                if (paper != null && !paper.equals(refs.get(0).get("paperId")))
                    errors.add(issue("paperId", "PAPER_REFERENCE_MISMATCH", "Package paperId does not match selected chapter"));
                UUID book = uuid(root.path("bookId"));
                if (book == null) book = uuid(root.path("book").path("id"));
                if (book != null && !exists("select exists(select 1 from book where id=? and subject_id=? and (paper_id is null or paper_id=?))", book, refs.get(0).get("subjectId"), refs.get(0).get("paperId")))
                    errors.add(issue("bookId", "BOOK_REFERENCE_MISMATCH", "Book does not belong to selected chapter subject/paper"));
            }
        }
        JsonNode blocks = root.path("blocks");
        if (!blocks.isArray() || blocks.isEmpty())
            errors.add(issue("blocks", "BLOCKS_REQUIRED", "At least one block is required"));
        else if (blocks.size() > 500)
            errors.add(issue("blocks", "BLOCK_LIMIT_EXCEEDED", "A package may contain at most 500 blocks"));
        Set<String> blockIds = new HashSet<>(), itemIds = new HashSet<>(), questionIds = new HashSet<>();
        int[] count = {0};
        if (blocks.isArray()) for (int i = 0; i < blocks.size(); i++) {
            JsonNode b = blocks.get(i);
            String p = "blocks[" + i + "]";
            checkAllowed(b, Set.of("externalId", "blockType", "title", "numberLabel", "displayOrder", "metadata", "items"), p, errors);
            String ext = b.path("externalId").asText("");
            if (ext.isBlank())
                errors.add(issue(p + ".externalId", "BLOCK_EXTERNAL_ID_REQUIRED", "Every package block requires a stable externalId"));
            else if (!blockIds.add(ext))
                errors.add(issue(p + ".externalId", "DUPLICATE_EXTERNAL_ID", "Duplicate block externalId"));
            String bt = b.path("blockType").asText("");
            if (!BLOCK_TYPES.contains(bt))
                errors.add(issue(p + ".blockType", "INVALID_BLOCK_TYPE", "Unsupported block type"));
            if (b.path("numberLabel").asText("").length() > 120)
                errors.add(issue(p + ".numberLabel", "LABEL_TOO_LONG", "numberLabel cannot exceed 120 characters"));
            if (b.path("title").asText("").length() > 240)
                errors.add(issue(p + ".title", "TITLE_TOO_LONG", "Block title cannot exceed 240 characters"));
            if (b.has("metadata") && !b.path("metadata").isObject())
                errors.add(issue(p + ".metadata", "OBJECT_REQUIRED", "metadata must be an object"));
            if (b.has("displayOrder") && (!b.path("displayOrder").isIntegralNumber() || !b.path("displayOrder").canConvertToInt() || b.path("displayOrder").asInt() < 0))
                errors.add(issue(p + ".displayOrder", "INVALID_DISPLAY_ORDER", "displayOrder must be a non-negative integer"));
            if (!b.path("items").isArray())
                errors.add(issue(p + ".items", "ITEMS_REQUIRED", "Block items must be an array"));
            validateItems(b.path("items"), p + ".items", 1, count, itemIds, questionIds, errors, warnings);
        }
        if (count[0] > MAX_ITEMS)
            errors.add(issue("blocks", "ITEM_LIMIT_EXCEEDED", "Package exceeds maximum of " + MAX_ITEMS + " nested items"));
        Set<String> passageIds = new HashSet<>(), situationRefs = new HashSet<>();
        collectSituationRefs(blocks, passageIds, situationRefs);
        for (String ref : situationRefs)
            if (!passageIds.contains(ref))
                errors.add(issue("blocks", "SITUATION_REFERENCE_NOT_FOUND", "Referenced shared passage/situation not found: " + ref));
        validateMediaManifest(root, errors, warnings);
        if (!mediaBytesProvided && root.path("mediaManifest").isArray() && !root.path("mediaManifest").isEmpty())
            errors.add(issue("mediaManifest", "MEDIA_REQUIRES_ZIP", "Packages with media attachments must be uploaded as a ZIP package"));
        return Map.of("valid", errors.isEmpty(), "schemaVersion", "2.0", "chapterId", chapter == null ? "" : chapter.toString(), "blockCount", blocks.isArray() ? blocks.size() : 0, "itemCount", count[0], "errors", errors, "warnings", warnings);
    }

    private void validateItems(JsonNode items, String path, int depth, int[] count, Set<String> ids, Set<String> qids, List<Map<String, Object>> errors, List<Map<String, Object>> warnings) {
        if (!items.isArray()) return;
        if (depth > MAX_DEPTH) {
            errors.add(issue(path, "MAX_DEPTH_EXCEEDED", "Maximum nesting depth is " + MAX_DEPTH));
            return;
        }
        for (int i = 0; i < items.size(); i++) {
            JsonNode n = items.get(i);
            String p = path + "[" + i + "]";
            count[0]++;
            checkAllowed(n, Set.of("externalId", "nodeType", "title", "numberLabel", "displayOrder", "metadata", "question", "mediaRef", "children"), p, errors);
            String type = n.path("nodeType").asText("");
            if (!NODE_TYPES.contains(type))
                errors.add(issue(p + ".nodeType", "INVALID_NODE_TYPE", "Unsupported nodeType"));
            if (n.path("numberLabel").asText("").length() > 120)
                errors.add(issue(p + ".numberLabel", "LABEL_TOO_LONG", "numberLabel cannot exceed 120 characters"));
            if (n.path("question").path("numberLabel").asText("").length() > 120)
                errors.add(issue(p + ".question.numberLabel", "LABEL_TOO_LONG", "Question numberLabel cannot exceed 120 characters"));
            if (n.path("title").asText("").length() > 240)
                errors.add(issue(p + ".title", "TITLE_TOO_LONG", "Item title cannot exceed 240 characters"));
            if (n.has("metadata") && !n.path("metadata").isObject())
                errors.add(issue(p + ".metadata", "OBJECT_REQUIRED", "metadata must be an object"));
            if (n.has("displayOrder") && (!n.path("displayOrder").isIntegralNumber() || !n.path("displayOrder").canConvertToInt() || n.path("displayOrder").asInt() < 0))
                errors.add(issue(p + ".displayOrder", "INVALID_DISPLAY_ORDER", "displayOrder must be a non-negative integer"));
            String ext = n.path("externalId").asText("");
            if (ext.isBlank())
                errors.add(issue(p + ".externalId", "ITEM_EXTERNAL_ID_REQUIRED", "Every item needs a stable externalId for safe incremental imports"));
            else if (!ids.add(ext))
                errors.add(issue(p + ".externalId", "DUPLICATE_EXTERNAL_ID", "Nested externalId must be unique within package"));
            if ("QUESTION".equals(type)) {
                JsonNode question = n.path("question");
                if (!question.isObject())
                    errors.add(issue(p + ".question", "QUESTION_PAYLOAD_REQUIRED", "QUESTION node requires a question object"));
                checkAllowed(question, Set.of("externalId", "numberLabel", "questionType", "subtype", "languageCode", "marks", "stem", "topicExternalId", "boardYears", "mcqOptions", "mcqExplanation", "subparts", "situationRef", "mediaRefs", "tags", "classifications", "finalAnswer", "solution", "metadata", "translations", "sourceLabel", "sourceYear", "sourceTag", "examBoard"), p + ".question", errors);
                String qid = n.path("question").path("externalId").asText("");
                if (qid.isBlank())
                    errors.add(issue(p + ".question.externalId", "QUESTION_EXTERNAL_ID_REQUIRED", "Question externalId is required"));
                else if (!qids.add(qid))
                    errors.add(issue(p + ".question.externalId", "DUPLICATE_QUESTION_EXTERNAL_ID", "Duplicate question externalId"));
                String qt = n.path("question").path("questionType").asText("");
                if (!Set.of("MCQ", "CQ", "SHORT", "NUMERICAL", "OTHER").contains(qt))
                    errors.add(issue(p + ".question.questionType", "INVALID_QUESTION_TYPE", "Unsupported questionType"));
                String lang = n.path("question").path("languageCode").asText("bn").trim().toLowerCase(Locale.ROOT);
                if (!Set.of("bn", "en").contains(lang))
                    errors.add(issue(p + ".question.languageCode", "INVALID_LANGUAGE", "languageCode must be bn or en"));
                JsonNode translations = n.path("question").path("translations");
                if (!translations.isMissingNode() && !translations.isArray())
                    errors.add(issue(p + ".question.translations", "ARRAY_REQUIRED", "translations must be an array"));
                Set<String> translationLanguages = new HashSet<>();
                translationLanguages.add(lang);
                if (translations.isArray()) {
                    if (translations.size() > 1)
                        errors.add(issue(p + ".question.translations", "TOO_MANY_TRANSLATIONS", "Only bn and en versions are supported"));
                    for (int ti = 0; ti < translations.size(); ti++) {
                        JsonNode tr = translations.get(ti);
                        String tp = p + ".question.translations[" + ti + "]";
                        checkAllowed(tr, Set.of("languageCode", "stem", "marks", "mcqOptions", "mcqExplanation", "finalAnswer", "solution", "mediaRefs", "subparts", "metadata"), tp, errors);
                        String tl = tr.path("languageCode").asText("").trim().toLowerCase(Locale.ROOT);
                        if (!Set.of("bn", "en").contains(tl))
                            errors.add(issue(tp + ".languageCode", "INVALID_LANGUAGE", "translation languageCode must be bn or en"));
                        else if (!translationLanguages.add(tl))
                            errors.add(issue(tp + ".languageCode", "DUPLICATE_LANGUAGE", "Each question package may contain only one version per language"));
                        if (tr.path("stem").asText("").isBlank())
                            errors.add(issue(tp + ".stem", "STEM_REQUIRED", "Translation stem is required"));
                        if (tr.has("marks") && (!tr.path("marks").isNumber() || tr.path("marks").decimalValue().signum() < 0))
                            errors.add(issue(tp + ".marks", "INVALID_MARKS", "marks must be a non-negative number"));
                        if (tr.has("mcqOptions") && !tr.path("mcqOptions").isArray())
                            errors.add(issue(tp + ".mcqOptions", "ARRAY_REQUIRED", "mcqOptions must be an array"));
                        if ("MCQ".equals(qt) && (!tr.path("mcqOptions").isArray() || tr.path("mcqOptions").size() < 2))
                            errors.add(issue(tp + ".mcqOptions", "MCQ_OPTIONS_REQUIRED", "MCQ translation requires at least two options"));
                        if (tr.path("mcqOptions").isArray()) {
                            int correctCount = 0;
                            Set<String> optionKeys = new HashSet<>();
                            for (int oi = 0; oi < tr.path("mcqOptions").size(); oi++) {
                                JsonNode option = tr.path("mcqOptions").get(oi);
                                String op = tp + ".mcqOptions[" + oi + "]";
                                checkAllowed(option, Set.of("optionKey", "optionText", "correct"), op, errors);
                                String key = option.path("optionKey").asText("").trim().toUpperCase(Locale.ROOT);
                                if (key.isBlank() || option.path("optionText").asText("").isBlank() || !option.has("correct") || !option.path("correct").isBoolean())
                                    errors.add(issue(op, "INVALID_MCQ_OPTION", "Each option requires optionKey, optionText and boolean correct"));
                                if (!key.isBlank() && !optionKeys.add(key))
                                    errors.add(issue(op + ".optionKey", "DUPLICATE_OPTION_KEY", "MCQ option keys must be unique"));
                                if (option.path("correct").asBoolean(false)) correctCount++;
                            }
                            if ("MCQ".equals(qt) && correctCount != 1)
                                errors.add(issue(tp + ".mcqOptions", "MCQ_CORRECT_COUNT", "Exactly one translation option must be correct"));
                        }
                        if ("CQ".equals(qt) && (!tr.path("subparts").isArray() || tr.path("subparts").isEmpty()))
                            errors.add(issue(tp + ".subparts", "CQ_SUBPARTS_REQUIRED", "CQ translation requires structured subparts"));
                        if (tr.path("subparts").isArray()) {
                            for (int pi = 0; pi < tr.path("subparts").size(); pi++) {
                                JsonNode part = tr.path("subparts").get(pi);
                                String pp = tp + ".subparts[" + pi + "]";
                                checkAllowed(part, Set.of("label", "body", "marks", "mediaRefs"), pp, errors);
                                if (part.path("label").asText("").isBlank() || part.path("body").asText("").isBlank())
                                    errors.add(issue(pp, "INVALID_CQ_SUBPART", "Each CQ subpart requires label and body"));
                                if (part.has("mediaRefs") && !part.path("mediaRefs").isArray())
                                    errors.add(issue(pp + ".mediaRefs", "ARRAY_REQUIRED", "mediaRefs must be an array"));
                                if (part.has("marks") && (!part.path("marks").isNumber() || part.path("marks").decimalValue().signum() < 0))
                                    errors.add(issue(pp + ".marks", "INVALID_MARKS", "marks must be a non-negative number"));
                            }
                        }
                        if (tr.has("mediaRefs") && !tr.path("mediaRefs").isArray())
                            errors.add(issue(tp + ".mediaRefs", "ARRAY_REQUIRED", "mediaRefs must be an array"));
                        if (tr.has("subparts") && !tr.path("subparts").isArray())
                            errors.add(issue(tp + ".subparts", "ARRAY_REQUIRED", "subparts must be an array"));
                    }
                }
                if (n.path("question").path("externalId").asText("").length() > 160)
                    errors.add(issue(p + ".question.externalId", "EXTERNAL_ID_TOO_LONG", "Question externalId cannot exceed 160 characters"));
                if (n.path("question").has("marks") && (!n.path("question").path("marks").isNumber() || n.path("question").path("marks").decimalValue().signum() < 0 || n.path("question").path("marks").decimalValue().precision() > 7 || n.path("question").path("marks").decimalValue().scale() > 2))
                    errors.add(issue(p + ".question.marks", "INVALID_MARKS", "marks must be a non-negative decimal with at most 7 digits and 2 decimal places"));
                if (n.path("question").path("stem").asText("").isBlank())
                    errors.add(issue(p + ".question.stem", "STEM_REQUIRED", "Question stem is required"));
                for (String arrayField : List.of("boardYears", "mediaRefs", "tags", "classifications", "subparts"))
                    if (n.path("question").has(arrayField) && !n.path("question").path(arrayField).isArray())
                        errors.add(issue(p + ".question." + arrayField, "ARRAY_REQUIRED", arrayField + " must be an array"));
                if (n.path("question").has("metadata") && !n.path("question").path("metadata").isObject())
                    errors.add(issue(p + ".question.metadata", "OBJECT_REQUIRED", "metadata must be an object"));
                if (n.path("question").path("subtype").asText("CUSTOM").length() > 80)
                    errors.add(issue(p + ".question.subtype", "SUBTYPE_TOO_LONG", "Subtype cannot exceed 80 characters"));
                if (n.path("question").has("sourceYear") && (!n.path("question").path("sourceYear").canConvertToInt()
                        || n.path("question").path("sourceYear").asInt() < 1950 || n.path("question").path("sourceYear").asInt() > 2150))
                    errors.add(issue(p + ".question.sourceYear", "INVALID_SOURCE_YEAR", "sourceYear must be between 1950 and 2150"));
                if (n.path("question").path("sourceLabel").asText("").length() > 120
                        || n.path("question").path("sourceTag").asText("").length() > 120)
                    errors.add(issue(p + ".question.sourceLabel", "SOURCE_LABEL_TOO_LONG", "Source label/tag cannot exceed 120 characters"));
                for (JsonNode tag : n.path("question").path("tags"))
                    if (tag.asText("").isBlank() || tag.asText("").length() > 80)
                        errors.add(issue(p + ".question.tags", "INVALID_TAG", "Tag codes must be 1-80 characters"));
                for (JsonNode classification : n.path("question").path("classifications"))
                    if (classification.asText("").isBlank() || classification.asText("").length() > 80)
                        errors.add(issue(p + ".question.classifications", "INVALID_CLASSIFICATION", "Classification codes must be 1-80 characters"));
                if ("MCQ".equals(qt)) {
                    JsonNode opts = n.path("question").path("mcqOptions");
                    if (!opts.isArray() || opts.size() < 2)
                        errors.add(issue(p + ".question.mcqOptions", "MCQ_OPTIONS_REQUIRED", "MCQ needs at least two options"));
                    else {
                        int correct = 0;
                        Set<String> keys = new HashSet<>();
                        for (JsonNode o : opts) {
                            if (o.path("correct").asBoolean(false)) correct++;
                            String k = o.path("optionKey").asText("");
                            if (k.isBlank() || k.length() > 5 || !keys.add(k))
                                errors.add(issue(p + ".question.mcqOptions", "INVALID_OPTION_KEY", "Option keys must be 1-5 characters and unique"));
                            if (o.path("optionText").asText("").isBlank())
                                errors.add(issue(p + ".question.mcqOptions", "OPTION_TEXT_REQUIRED", "Every option needs optionText"));
                        }
                        if (correct != 1)
                            errors.add(issue(p + ".question.mcqOptions", "MCQ_CORRECT_COUNT", "Exactly one option must be correct"));
                    }
                }
                JsonNode sub = n.path("question").path("subparts");
                if ("CQ".equals(qt) && (!sub.isArray() || sub.isEmpty()))
                    errors.add(issue(p + ".question.subparts", "CQ_SUBPARTS_REQUIRED", "CQ requires structured subparts"));
                if (sub.isArray()) {
                    Set<String> labels = new HashSet<>();
                    for (int si = 0; si < sub.size(); si++) {
                        JsonNode part = sub.get(si);
                        checkAllowed(part, Set.of("label", "body", "marks", "mediaRefs"), p + ".question.subparts[" + si + "]", errors);
                        String label = part.path("label").asText("");
                        if (label.isBlank() || !labels.add(label))
                            errors.add(issue(p + ".question.subparts[" + si + "].label", "INVALID_CQ_SUBPART_LABEL", "CQ subpart labels must be non-empty and unique"));
                        if (part.path("body").asText("").isBlank())
                            errors.add(issue(p + ".question.subparts[" + si + "].body", "CQ_SUBPART_BODY_REQUIRED", "CQ subpart body is required"));
                    }
                }
                JsonNode bys = n.path("question").path("boardYears");
                if (bys.isArray()) for (int bi = 0; bi < bys.size(); bi++) {
                    JsonNode by = bys.get(bi);
                    checkAllowed(by, Set.of("boardCode", "boardName", "year", "session"), p + ".question.boardYears[" + bi + "]", errors);
                    if (by.path("boardCode").asText("").isBlank() || by.path("boardCode").asText("").length() > 40)
                        errors.add(issue(p + ".question.boardYears[" + bi + "].boardCode", "BOARD_CODE_REQUIRED", "boardCode is required and must not exceed 40 characters"));
                    if (by.path("boardName").asText("").length() > 120)
                        errors.add(issue(p + ".question.boardYears[" + bi + "].boardName", "BOARD_NAME_TOO_LONG", "boardName cannot exceed 120 characters"));
                    if (by.path("session").asText("").length() > 80)
                        errors.add(issue(p + ".question.boardYears[" + bi + "].session", "SESSION_TOO_LONG", "session cannot exceed 80 characters"));
                    int year = by.path("year").asInt(0);
                    if (!by.path("year").isIntegralNumber() || year < 1950 || year > 2150)
                        errors.add(issue(p + ".question.boardYears[" + bi + "].year", "INVALID_EXAM_YEAR", "Exam year must be between 1950 and 2150"));
                }
                Set<String> attachedRefs = new HashSet<>();
                for (JsonNode ref : n.path("question").path("mediaRefs"))
                    if (!attachedRefs.add(ref.asText()))
                        errors.add(issue(p + ".question.mediaRefs", "DUPLICATE_MEDIA_REFERENCE", "A media asset may only be attached once per question version"));
                for (JsonNode part : n.path("question").path("subparts"))
                    for (JsonNode ref : part.path("mediaRefs"))
                        if (!attachedRefs.add(ref.asText()))
                            errors.add(issue(p + ".question.subparts.mediaRefs", "DUPLICATE_MEDIA_REFERENCE", "A media asset may only be attached once per question version"));
                JsonNode solution = n.path("question").path("solution");
                if (n.path("question").has("solution") && !solution.isObject())
                    errors.add(issue(p + ".question.solution", "OBJECT_REQUIRED", "solution must be an object"));
                if (solution.isObject()) {
                    checkAllowed(solution, Set.of("summary", "finalAnswer", "steps"), p + ".question.solution", errors);
                    JsonNode steps = solution.path("steps");
                    if (solution.has("steps") && !steps.isArray())
                        errors.add(issue(p + ".question.solution.steps", "ARRAY_REQUIRED", "solution steps must be an array"));
                    if (steps.isArray()) for (int si = 0; si < steps.size(); si++) {
                        checkAllowed(steps.get(si), Set.of("title", "body", "mediaRefs", "metadata"), p + ".question.solution.steps[" + si + "]", errors);
                        if (steps.get(si).path("body").asText("").isBlank())
                            errors.add(issue(p + ".question.solution.steps[" + si + "].body", "SOLUTION_STEP_BODY_REQUIRED", "Solution step body is required"));
                        Set<String> stepRefs = new HashSet<>();
                        for (JsonNode ref : steps.get(si).path("mediaRefs"))
                            if (!stepRefs.add(ref.asText()))
                                errors.add(issue(p + ".question.solution.steps[" + si + "].mediaRefs", "DUPLICATE_MEDIA_REFERENCE", "A media asset may only be attached once per solution step"));
                    }
                }
            } else if ("MEDIA".equals(type)) {
                if (n.path("mediaRef").asText("").isBlank())
                    errors.add(issue(p + ".mediaRef", "MEDIA_REFERENCE_REQUIRED", "MEDIA node requires mediaRef"));
                if (ext.isBlank())
                    errors.add(issue(p + ".externalId", "MEDIA_EXTERNAL_ID_REQUIRED", "MEDIA node requires externalId for stable mapping"));
            }
            if (n.has("children") && !n.path("children").isArray())
                errors.add(issue(p + ".children", "ARRAY_REQUIRED", "children must be an array"));
            validateItems(n.path("children"), p + ".children", depth + 1, count, ids, qids, errors, warnings);
        }
    }

    private void collectSituationRefs(JsonNode nodes, Set<String> passages, Set<String> refs) {
        if (!nodes.isArray()) return;
        for (JsonNode n : nodes) {
            String type = n.path("nodeType").asText();
            String ext = n.path("externalId").asText("");
            if ("PASSAGE".equals(type) && !ext.isBlank()) passages.add(ext);
            String situation = n.path("question").path("situationRef").asText("");
            if (!situation.isBlank()) refs.add(situation);
            collectSituationRefs(n.path("children"), passages, refs);
        }
    }

    private void checkAllowed(JsonNode node, Set<String> allowed, String path, List<Map<String, Object>> errors) {
        if (node == null || !node.isObject()) return;
        node.fieldNames().forEachRemaining(name -> {
            if (!allowed.contains(name))
                errors.add(issue(path + "." + name, "UNKNOWN_PROPERTY", "Unknown property is not allowed"));
        });
    }

    private void validateMediaManifest(JsonNode root, List<Map<String, Object>> errors, List<Map<String, Object>> warnings) {
        JsonNode manifest = root.path("mediaManifest");
        if (!manifest.isArray()) {
            Set<String> usedWithoutManifest = new HashSet<>();
            collectMediaRefs(root.path("blocks"), usedWithoutManifest);
            for (String ref : usedWithoutManifest)
                errors.add(issue("mediaManifest", "MISSING_MEDIA_MANIFEST", "Media reference has no mediaManifest entry: " + ref));
            return;
        }
        Set<String> refs = new HashSet<>(), paths = new HashSet<>(), names = new HashSet<>();
        if (manifest.size() > 200)
            errors.add(issue("mediaManifest", "MEDIA_COUNT_LIMIT", "A package may contain at most 200 media assets"));
        for (int i = 0; i < manifest.size(); i++) {
            JsonNode m = manifest.get(i);
            String p = "mediaManifest[" + i + "]";
            checkAllowed(m, Set.of("externalId", "path", "mimeType", "sha256", "size", "caption", "altText", "role", "placement"), p, errors);
            String id = m.path("externalId").asText("");
            String path = m.path("path").asText("");
            String mime = m.path("mimeType").asText("");
            String sha = m.path("sha256").asText("");
            if (id.isBlank() || !refs.add(id))
                errors.add(issue(p + ".externalId", "DUPLICATE_OR_MISSING_MEDIA_ID", "Media externalId must be non-empty and unique"));
            if (path.isBlank() || path.startsWith("/") || path.contains("\\") || (Arrays.asList(path.split("/")).contains("..") || Arrays.asList(path.split("/")).contains(".")) || path.matches("^[A-Za-z]:.*"))
                errors.add(issue(p + ".path", "UNSAFE_MEDIA_PATH", "Media path must be a safe relative ZIP path"));
            String base = path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
            if (!paths.add(path.toLowerCase(Locale.ROOT)) || !names.add(base))
                errors.add(issue(p + ".path", "DUPLICATE_MEDIA_FILENAME", "Duplicate media path or filename"));
            if (!Set.of("image/jpeg", "image/png", "image/webp").contains(mime))
                errors.add(issue(p + ".mimeType", "UNSUPPORTED_MEDIA_TYPE", "Only JPEG, PNG and WebP are supported"));
            String role = m.path("role").asText("ILLUSTRATION");
            if (!Set.of("STATEMENT", "ILLUSTRATION", "GRAPH", "DIAGRAM", "OTHER").contains(role))
                errors.add(issue(p + ".role", "INVALID_MEDIA_ROLE", "Unsupported attachment role"));
            if (!sha.matches("(?i)^[a-f0-9]{64}$"))
                errors.add(issue(p + ".sha256", "INVALID_CHECKSUM", "A SHA-256 checksum is required"));
            if (m.has("size") && (!m.path("size").canConvertToLong() || m.path("size").asLong() <= 0 || m.path("size").asLong() > 15_000_000))
                errors.add(issue(p + ".size", "INVALID_MEDIA_SIZE", "Media size must be between 1 byte and 15 MB"));
        }
        Set<String> used = new HashSet<>();
        collectMediaRefs(root.path("blocks"), used);
        for (String ref : used)
            if (!refs.contains(ref))
                errors.add(issue("mediaManifest", "MISSING_MEDIA_REFERENCE", "Referenced media not declared: " + ref));
        for (String ref : refs)
            if (!used.contains(ref)) warnings.add(issue("mediaManifest", "UNUSED_MEDIA", "Unused media asset: " + ref));
    }

    private void collectAttachableMediaRefs(JsonNode nodes, Set<String> used) {
        if (!nodes.isArray()) return;
        for (JsonNode n : nodes) {
            String type = n.path("nodeType").asText();
            if ("MEDIA".equals(type) && n.hasNonNull("mediaRef")) used.add(n.path("mediaRef").asText());
            if ("QUESTION".equals(type)) {
                JsonNode q = n.path("question");
                collectQuestionMediaRefs(q, used);
                JsonNode translations = q.path("translations");
                if (translations.isArray()) for (JsonNode tr : translations) collectQuestionMediaRefs(tr, used);
            }
            collectAttachableMediaRefs(n.path("children"), used);
        }
    }

    private void collectQuestionMediaRefs(JsonNode q, Set<String> used) {
        for (JsonNode ref : q.path("mediaRefs")) used.add(ref.asText());
        for (JsonNode part : q.path("subparts"))
            for (JsonNode ref : part.path("mediaRefs")) used.add(ref.asText());
        for (JsonNode step : q.path("solution").path("steps"))
            for (JsonNode ref : step.path("mediaRefs")) used.add(ref.asText());
    }

    private void collectMediaRefs(JsonNode nodes, Set<String> used) {
        if (!nodes.isArray()) return;
        for (JsonNode n : nodes) {
            if (n.hasNonNull("mediaRef")) used.add(n.path("mediaRef").asText());
            JsonNode q = n.path("question");
            for (JsonNode x : q.path("mediaRefs")) used.add(x.asText());
            for (JsonNode x : q.path("subparts")) for (JsonNode m : x.path("mediaRefs")) used.add(m.asText());
            for (JsonNode x : q.path("solution").path("steps"))
                for (JsonNode m : x.path("mediaRefs")) used.add(m.asText());
            for (JsonNode tr : q.path("translations")) {
                for (JsonNode x : tr.path("mediaRefs")) used.add(x.asText());
                for (JsonNode x : tr.path("subparts")) for (JsonNode m : x.path("mediaRefs")) used.add(m.asText());
                for (JsonNode x : tr.path("solution").path("steps"))
                    for (JsonNode m : x.path("mediaRefs")) used.add(m.asText());
            }
            collectMediaRefs(n.path("children"), used);
        }
    }

    public Map<String, Object> validateZip(MultipartFile file, UUID chapterId) {
        List<Map<String, Object>> errors = new ArrayList<>();
        Map<String, Object> base = Map.of("valid", false, "schemaVersion", "2.0", "chapterId", "", "blockCount", 0, "itemCount", 0, "zipEntryCount", 0, "mediaCount", 0, "errors", errors, "warnings", List.of());
        if (file == null || file.isEmpty()) {
            errors.add(issue("$", "ZIP_EMPTY", "ZIP package is empty"));
            return base;
        }
        if (file.getSize() > 30_000_000) {
            errors.add(issue("$", "ZIP_SIZE_LIMIT", "Compressed ZIP size exceeds 30 MB"));
            return base;
        }
        try {
            Map<String, byte[]> entries = readZip(new ByteArrayInputStream(file.getBytes()));
            byte[] manifestBytes = entries.get("manifest.json");
            if (manifestBytes == null) {
                errors.add(issue("manifest.json", "MANIFEST_REQUIRED", "ZIP must contain manifest.json at its root"));
                return base;
            }
            JsonNode root = mapper.readTree(manifestBytes);
            Map<String, Object> validation = validatePackage(root, chapterId, true);
            errors.addAll((List<Map<String, Object>>) validation.get("errors"));
            List<Map<String, Object>> warnings = new ArrayList<>((List<Map<String, Object>>) validation.get("warnings"));
            Set<String> referencedPaths = new HashSet<>();
            for (JsonNode m : root.path("mediaManifest")) {
                String path = m.path("path").asText();
                byte[] bytes = entries.get(path);
                if (bytes == null) {
                    errors.add(issue("mediaManifest." + m.path("externalId").asText(), "MEDIA_FILE_MISSING", "Referenced file is missing from ZIP: " + path));
                    continue;
                }
                referencedPaths.add(path);
                if (!sha256(bytes).equalsIgnoreCase(m.path("sha256").asText()))
                    errors.add(issue("mediaManifest." + m.path("externalId").asText() + ".sha256", "CHECKSUM_MISMATCH", "SHA-256 does not match ZIP file"));
                if (m.has("size") && m.path("size").asLong() != bytes.length)
                    errors.add(issue("mediaManifest." + m.path("externalId").asText() + ".size", "MEDIA_SIZE_MISMATCH", "Declared size does not match ZIP file"));
                String mime = m.path("mimeType").asText();
                if (!detectMime(bytes).equals(mime))
                    errors.add(issue("mediaManifest." + m.path("externalId").asText() + ".mimeType", "MIME_MISMATCH", "File signature does not match declared MIME type"));
                String lower = path.toLowerCase(Locale.ROOT);
                if ((mime.equals("image/jpeg") && !(lower.endsWith(".jpg") || lower.endsWith(".jpeg"))) || (mime.equals("image/png") && !lower.endsWith(".png")) || (mime.equals("image/webp") && !lower.endsWith(".webp")))
                    errors.add(issue("mediaManifest." + m.path("externalId").asText() + ".path", "EXTENSION_MISMATCH", "File extension does not match MIME type"));
            }
            for (String path : entries.keySet())
                if (!path.equals("manifest.json") && !referencedPaths.contains(path))
                    errors.add(issue(path, "UNREFERENCED_ZIP_FILE", "ZIP contains a file not declared in mediaManifest"));
            return Map.of("valid", errors.isEmpty(), "schemaVersion", "2.0", "chapterId", Objects.toString(validation.get("chapterId"), ""), "blockCount", validation.get("blockCount"), "itemCount", validation.get("itemCount"), "zipEntryCount", entries.size(), "mediaCount", referencedPaths.size(), "errors", errors, "warnings", warnings);
        } catch (Exception e) {
            errors.add(issue("$", "ZIP_INVALID", Objects.toString(e.getMessage(), "Invalid ZIP package")));
            return base;
        }
    }

    @Transactional
    public Map<String, Object> importZip(MultipartFile file, UUID chapterId, UUID actor, String mode, boolean submitForReview, String idempotencyKey) {
        if (file == null || file.isEmpty()) throw bad("ZIP package is empty");
        if (idempotencyKey != null && idempotencyKey.length() > 160)
            throw bad("idempotencyKey cannot exceed 160 characters");
        if (file.getSize() > 30_000_000)
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "ZIP compressed size exceeds 30 MB");
        try {
            byte[] archive = file.getBytes();
            Map<String, byte[]> entries = readZip(new ByteArrayInputStream(archive));
            byte[] manifestBytes = entries.get("manifest.json");
            if (manifestBytes == null) throw bad("ZIP must contain manifest.json at its root");
            JsonNode root = mapper.readTree(manifestBytes);
            Map<String, Object> validation = validatePackage(root, chapterId, true);
            if (!Boolean.TRUE.equals(validation.get("valid")))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Package validation failed: " + validation.get("errors"));
            UUID resolvedChapter = chapterId != null ? chapterId : uuid(root.path("chapterId"));
            if (resolvedChapter == null) resolvedChapter = uuid(root.path("chapter").path("id"));
            String zipScope = "CHAPTER_PACKAGE_ZIP:" + resolvedChapter;
            String zipHash = sha256(sha256(archive) + "|" + mode + "|" + submitForReview);
            if (idempotencyKey != null && !idempotencyKey.isBlank()) {
                List<Map<String, Object>> old = db.query("select request_hash,response_body from idempotency_record where scope=? and idempotency_key=?", (rs, n) -> Map.of("hash", rs.getString(1), "body", readJson(rs.getString(2))), zipScope, idempotencyKey);
                if (!old.isEmpty()) {
                    if (!zipHash.equals(old.get(0).get("hash")))
                        throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key was used with a different ZIP package");
                    return mapper.convertValue(old.get(0).get("body"), new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {
                    });
                }
            }
            Map<String, JsonNode> manifest = new LinkedHashMap<>();
            Map<String, byte[]> mediaBytes = new LinkedHashMap<>();
            Set<String> usedPaths = new HashSet<>();
            for (JsonNode m : root.path("mediaManifest")) {
                String ref = m.path("externalId").asText();
                String path = m.path("path").asText();
                byte[] bytes = entries.get(path);
                if (bytes == null) throw bad("Referenced media file is missing from ZIP: " + path);
                if (!sha256(bytes).equalsIgnoreCase(m.path("sha256").asText()))
                    throw bad("Media checksum mismatch: " + path);
                if (m.has("size") && m.path("size").asLong() != bytes.length) throw bad("Media size mismatch: " + path);
                String mime = m.path("mimeType").asText();
                if (!detectMime(bytes).equals(mime)) throw bad("Media MIME mismatch: " + path);
                String lower = path.toLowerCase(Locale.ROOT);
                if ((mime.equals("image/jpeg") && !(lower.endsWith(".jpg") || lower.endsWith(".jpeg"))) || (mime.equals("image/png") && !lower.endsWith(".png")) || (mime.equals("image/webp") && !lower.endsWith(".webp")))
                    throw bad("Media extension does not match MIME type: " + path);
                manifest.put(ref, m);
                mediaBytes.put(ref, bytes);
                usedPaths.add(path);
            }
            for (String path : entries.keySet())
                if (!path.equals("manifest.json") && !usedPaths.contains(path))
                    throw bad("ZIP contains an unreferenced file: " + path);
            Map<String, Object> imported = importPackage(root, chapterId, actor, mode, submitForReview, null, true);
            Set<String> createdBlockIds = new HashSet<>((List<String>) imported.get("createdBlockExternalIds"));
            Set<String> usedRefs = new HashSet<>();
            for (JsonNode block : root.path("blocks"))
                if (createdBlockIds.contains(block.path("externalId").asText()))
                    collectAttachableMediaRefs(block.path("items"), usedRefs);
            Map<String, UUID> assets = new HashMap<>();
            for (var e : manifest.entrySet()) {
                if (!usedRefs.contains(e.getKey())) continue;
                JsonNode m = e.getValue();
                String path = m.path("path").asText();
                String filename = path.substring(path.lastIndexOf('/') + 1);
                MediaDtos.MediaAssetResponse asset = media.upload(new ByteArrayMultipartFile(filename, mediaBytes.get(e.getKey()), m.path("mimeType").asText()), m.path("caption").asText(null), m.path("altText").asText(null), actor);
                assets.put(e.getKey(), asset.id());
            }
            attachPackageMedia(root.path("blocks"), resolvedChapter, assets, manifest, actor, createdBlockIds);
            Map<String, Object> result = new LinkedHashMap<>(imported);
            result.put("mediaAssetsCreated", assets.size());
            result.put("mediaStatus", "UPLOADED_AND_ATTACHED");
            if (idempotencyKey != null && !idempotencyKey.isBlank())
                db.update("insert into idempotency_record(scope,idempotency_key,request_hash,response_status,response_body) values(?,?,?,200,?::jsonb)", zipScope, idempotencyKey, zipHash, mapper.valueToTree(result).toString());
            return result;
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unable to read chapter ZIP package", e);
        }
    }

    private Map<String, byte[]> readZip(InputStream input) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        Set<String> names = new HashSet<>();
        Set<String> basenames = new HashSet<>();
        long total = 0;
        int count = 0;
        try (ZipInputStream zip = new ZipInputStream(input)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++count > 250) throw new IOException("ZIP entry count exceeds 250");
                String name = entry.getName();
                if (name == null || name.isBlank() || name.startsWith("/") || name.startsWith("\\") || name.contains("\\") || Arrays.asList(name.split("/")).contains("..") || Arrays.asList(name.split("/")).contains(".") || name.matches("^[A-Za-z]:.*"))
                    throw new IOException("Unsafe ZIP path: " + name);
                if (entry.isDirectory()) continue;
                String normalized = PathNormalizer.normalize(name);
                String base = normalized.substring(normalized.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
                if (!names.add(normalized.toLowerCase(Locale.ROOT)) || !basenames.add(base))
                    throw new IOException("Duplicate ZIP filename: " + name);
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = zip.read(buf)) != -1) {
                    total += n;
                    if (out.size() + n > 15_000_000 || total > 100_000_000)
                        throw new IOException("ZIP uncompressed size limit exceeded");
                    out.write(buf, 0, n);
                }
                entries.put(normalized, out.toByteArray());
                zip.closeEntry();
            }
        }
        return entries;
    }

    private void attachPackageMedia(JsonNode blocks, UUID chapterId, Map<String, UUID> assets, Map<String, JsonNode> manifest, UUID actor, Set<String> createdBlockIds) {
        for (JsonNode block : blocks) {
            String ext = block.path("externalId").asText("");
            if (!createdBlockIds.contains(ext)) continue;
            UUID blockId = db.query("select id from content_block where chapter_id=? and external_id=? order by created_at desc limit 1", rs -> rs.next() ? rs.getObject(1, UUID.class) : null, chapterId, ext);
            if (blockId != null) attachItemMedia(block.path("items"), blockId, assets, manifest, actor);
        }
    }

    private void attachItemMedia(JsonNode nodes, UUID blockId, Map<String, UUID> assets, Map<String, JsonNode> manifest, UUID actor) {
        if (!nodes.isArray()) return;
        for (JsonNode node : nodes) {
            if ("QUESTION".equals(node.path("nodeType").asText())) {
                JsonNode q = node.path("question");
                UUID qid = db.query("select id from question where external_id=?", rs -> rs.next() ? rs.getObject(1, UUID.class) : null,
                        q.path("externalId").asText());
                if (qid != null) {
                    String primaryLanguage = q.path("languageCode").asText("bn");
                    attachQuestionLanguageMedia(qid, primaryLanguage, q, assets, manifest, actor);
                    JsonNode translations = q.path("translations");
                    if (translations.isArray()) for (JsonNode tr : translations)
                        attachQuestionLanguageMedia(qid, tr.path("languageCode").asText(), tr, assets, manifest, actor);
                }
            }
            if ("MEDIA".equals(node.path("nodeType").asText())) {
                String ref = node.path("mediaRef").asText();
                UUID asset = assets.get(ref);
                if (asset != null) {
                    String ext = node.path("externalId").asText("");
                    if (!ext.isBlank())
                        db.update("update content_item set metadata=metadata || jsonb_build_object('mediaAssetId',?::text) where block_id=? and external_id=?", asset.toString(), blockId, ext);
                }
            }
            attachItemMedia(node.path("children"), blockId, assets, manifest, actor);
        }
    }

    private void attachQuestionLanguageMedia(UUID questionId, String language, JsonNode payload,
                                             Map<String, UUID> assets, Map<String, JsonNode> manifest, UUID actor) {
        UUID version = db.query("select current_version_id from question_language_state where question_id=? and language_code=?",
                rs -> rs.next() ? rs.getObject(1, UUID.class) : null, questionId, language);
        if (version == null) return;
        int order = db.queryForObject("select count(*) from question_media_attachment where question_version_id=?", Integer.class, version);
        for (JsonNode ref : payload.path("mediaRefs"))
            order = attachQuestionRef(version, ref.asText(), order, assets, manifest, actor);
        for (JsonNode part : payload.path("subparts"))
            for (JsonNode ref : part.path("mediaRefs"))
                order = attachQuestionRef(version, ref.asText(), order, assets, manifest, actor);

        UUID solutionVersion = db.query("""
            select sls.current_version_id from solution_language_state sls
            join solution so on so.id=sls.solution_id
            where so.question_id=? and sls.language_code=?
            """, rs -> rs.next() ? rs.getObject(1, UUID.class) : null, questionId, language);
        JsonNode steps = payload.path("solution").path("steps");
        if (solutionVersion == null || !steps.isArray()) return;
        for (int i = 0; i < steps.size(); i++) {
            UUID stepId = db.query("select id from solution_step where solution_version_id=? and step_no=?",
                    rs -> rs.next() ? rs.getObject(1, UUID.class) : null, solutionVersion, i + 1);
            if (stepId == null) continue;
            int stepOrder = db.queryForObject("select count(*) from solution_step_media_attachment where solution_step_id=?", Integer.class, stepId);
            for (JsonNode ref : steps.get(i).path("mediaRefs")) {
                UUID assetId = assets.get(ref.asText());
                if (assetId == null || exists("select exists(select 1 from solution_step_media_attachment where solution_step_id=? and media_asset_id=?)", stepId, assetId))
                    continue;
                JsonNode mediaInfo = manifest.get(ref.asText());
                media.attachStep(stepId, new MediaDtos.AttachRequest(assetId,
                        mediaInfo.path("role").asText("ILLUSTRATION"), stepOrder++,
                        mediaInfo.path("caption").asText(null), mediaInfo.path("altText").asText(null)), actor);
                String placement = mediaInfo.path("placement").asText("");
                if (!placement.isBlank())
                    db.update("update solution_step set metadata=jsonb_set(metadata,'{mediaPlacements}',coalesce(metadata->'mediaPlacements','{}'::jsonb)||jsonb_build_object(?::text,?),true) where id=?",
                            assetId.toString(), placement, stepId);
            }
        }
    }

    private int attachQuestionRef(UUID version, String ref, int order, Map<String, UUID> assets, Map<String, JsonNode> manifest, UUID actor) {
        UUID aid = assets.get(ref);
        if (aid == null || exists("select exists(select 1 from question_media_attachment where question_version_id=? and media_asset_id=?)", version, aid))
            return order;
        JsonNode m = manifest.get(ref);
        media.attachQuestion(version, new MediaDtos.AttachRequest(aid, m.path("role").asText("ILLUSTRATION"), order++, m.path("caption").asText(null), m.path("altText").asText(null)), actor);
        String placement = m.path("placement").asText("");
        if (!placement.isBlank())
            db.update("update question_version set metadata=jsonb_set(metadata,'{mediaPlacements}',coalesce(metadata->'mediaPlacements','{}'::jsonb)||jsonb_build_object(?::text,?),true) where id=?", aid.toString(), placement, version);
        return order;
    }

    private String detectMime(byte[] b) {
        if (b.length >= 3 && (b[0] & 255) == 255 && (b[1] & 255) == 216 && (b[2] & 255) == 255) return "image/jpeg";
        if (b.length >= 8 && (b[0] & 255) == 137 && b[1] == 80 && b[2] == 78 && b[3] == 71) return "image/png";
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P')
            return "image/webp";
        return "application/octet-stream";
    }

    private static final class PathNormalizer {
        static String normalize(String p) {
            return p.replace("\\", "/");
        }
    }

    private static final class ByteArrayMultipartFile implements MultipartFile {
        private final String name;
        private final byte[] data;
        private final String contentType;

        ByteArrayMultipartFile(String name, byte[] data, String contentType) {
            this.name = name;
            this.data = data;
            this.contentType = contentType;
        }

        public String getName() {
            return "file";
        }

        public String getOriginalFilename() {
            return name;
        }

        public String getContentType() {
            return contentType;
        }

        public boolean isEmpty() {
            return data.length == 0;
        }

        public long getSize() {
            return data.length;
        }

        public byte[] getBytes() {
            return data;
        }

        public InputStream getInputStream() {
            return new ByteArrayInputStream(data);
        }

        public void transferTo(java.io.File dest) throws IOException {
            java.nio.file.Files.write(dest.toPath(), data);
        }
    }

    @Transactional
    public Map<String, Object> importPackage(JsonNode root, UUID chapterId, UUID actor, String mode, boolean submitForReview, String idempotencyKey) {
        return importPackage(root, chapterId, actor, mode, submitForReview, idempotencyKey, false);
    }

    private Map<String, Object> importPackage(JsonNode root, UUID chapterId, UUID actor, String mode, boolean submitForReview, String idempotencyKey, boolean mediaBytesProvided) {
        if (!Set.of("CREATE_ONLY", "UPDATE_AS_NEW_VERSION", "SKIP_DUPLICATES").contains(mode))
            throw bad("Unsupported import mode");
        if (idempotencyKey != null && idempotencyKey.length() > 160)
            throw bad("idempotencyKey cannot exceed 160 characters");
        Map<String, Object> validation = validatePackage(root, chapterId, mediaBytesProvided);
        if (!Boolean.TRUE.equals(validation.get("valid")))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Package validation failed: " + validation.get("errors"));
        UUID chapter = chapterId != null ? chapterId : uuid(root.path("chapterId"));
        if (chapter == null) chapter = uuid(root.path("chapter").path("id"));
        persistCatalogTranslations(root, chapter);
        String scope = "CHAPTER_PACKAGE:" + chapter;
        String hash = sha256(root.toString() + "|" + mode + "|" + submitForReview);
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            List<Map<String, Object>> old = db.query("select request_hash,response_body from idempotency_record where scope=? and idempotency_key=?", (rs, n) -> Map.of("hash", rs.getString(1), "body", readJson(rs.getString(2))), scope, idempotencyKey);
            if (!old.isEmpty()) {
                if (!hash.equals(old.get(0).get("hash")))
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key was used with a different package");
                Object body = old.get(0).get("body");
                return mapper.convertValue(body, new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {
                });
            }
        }
        int[] counts = {0, 0, 0, 0, 0, 0};
        int createdBlocks = 0, updatedBlocks = 0, skippedBlocks = 0;
        List<String> createdBlockExternalIds = new ArrayList<>();
        JsonNode blocks = root.path("blocks");
        for (int i = 0; i < blocks.size(); i++) {
            JsonNode b = blocks.get(i);
            String blockExternalId = b.path("externalId").asText();
            UUID bid = db.query("select id from content_block where chapter_id=? and external_id=?",
                    rs -> rs.next() ? rs.getObject(1, UUID.class) : null, chapter, blockExternalId);
            boolean existingBlock = bid != null;
            if (existingBlock && "SKIP_DUPLICATES".equals(mode)) {
                skippedBlocks++;
                continue;
            }
            if (existingBlock && "CREATE_ONLY".equals(mode))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Block externalId already exists in this chapter: " + blockExternalId);
            if (existingBlock) {
                String oldStatus = db.queryForObject("select status from content_block where id=?", String.class, bid);
                if ("PUBLISHED".equals(oldStatus) || "ARCHIVED".equals(oldStatus))
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "Published/archived blocks are immutable for imports; create a new block revision: " + blockExternalId);
                db.update("update content_block set block_type=?,title=coalesce(?,title),number_label=coalesce(?,number_label),metadata=metadata || ?::jsonb,status=?,updated_at=now() where id=?",
                        b.path("blockType").asText(), b.path("title").asText(null), b.path("numberLabel").asText(null),
                        json(b.path("metadata")), submitForReview ? "SUBMITTED" : "DRAFT", bid);
                updatedBlocks++;
            } else {
                bid = UUID.randomUUID();
                db.update("insert into content_block(id,chapter_id,external_id,block_type,title,number_label,display_order,metadata,status,created_by) values(?,?,?,?,?,?,?,?::jsonb,?,?)", bid, chapter, blockExternalId, b.path("blockType").asText(), b.path("title").asText(null), b.path("numberLabel").asText(null), b.path("displayOrder").asInt(i), json(b.path("metadata")), submitForReview ? "SUBMITTED" : "DRAFT", actor);
                createdBlockExternalIds.add(blockExternalId);
                createdBlocks++;
            }
            importItems(b.path("items"), bid, null, chapter, actor, mode, submitForReview, counts);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("chapterId", chapter);
        result.put("createdBlocks", createdBlocks);
        result.put("updatedBlocks", updatedBlocks);
        result.put("skippedBlocks", skippedBlocks);
        result.put("createdItems", counts[0]);
        result.put("createdQuestions", counts[1]);
        result.put("updatedQuestions", counts[5]);
        result.put("skippedQuestions", counts[2]);
        result.put("skippedItems", counts[3]);
        result.put("updatedItems", counts[4]);
        result.put("createdBlockExternalIds", createdBlockExternalIds);
        result.put("status", submitForReview ? "SUBMITTED_FOR_REVIEW" : "DRAFT");
        if (idempotencyKey != null && !idempotencyKey.isBlank())
            db.update("insert into idempotency_record(scope,idempotency_key,request_hash,response_status,response_body) values(?,?,?,200,?::jsonb)", scope, idempotencyKey, hash, mapper.valueToTree(result).toString());
        return result;
    }

    private void persistCatalogTranslations(JsonNode root, UUID chapterId) {
        JsonNode chapter = root.path("chapter");
        String chapterEn = chapter.path("titleEn").asText("");
        String chapterBn = chapter.path("titleBn").asText("");
        if (!chapterEn.isBlank() || !chapterBn.isBlank()) {
            db.update("update chapter set title_en=coalesce(nullif(?,''),title_en),title_bn=coalesce(nullif(?,''),title_bn) where id=?",
                    chapterEn, chapterBn, chapterId);
        }
        JsonNode book = root.path("book");
        UUID bookId = uuid(root.path("bookId"));
        if (bookId == null) bookId = uuid(book.path("id"));
        String bookEn = book.path("titleEn").asText("");
        String bookBn = book.path("titleBn").asText("");
        if (bookId != null && (!bookEn.isBlank() || !bookBn.isBlank())) {
            int updated = db.update("update book set title_en=coalesce(nullif(?,''),title_en),title_bn=coalesce(nullif(?,''),title_bn) where id=?",
                    bookEn, bookBn, bookId);
            if (updated == 0) throw bad("Book not found while saving bilingual titles");
        }
    }

    private void importItems(JsonNode nodes, UUID block, UUID parent, UUID chapter, UUID actor, String mode, boolean submitForReview, int[] counts) {
        for (int i = 0; i < nodes.size(); i++) {
            JsonNode n = nodes.get(i);
            String type = n.path("nodeType").asText();
            String externalId = n.path("externalId").asText("");
            UUID existingItem = externalId.isBlank() ? null : db.query(
                    "select id from content_item where block_id=? and external_id=?",
                    rs -> rs.next() ? rs.getObject(1, UUID.class) : null, block, externalId);
            if (existingItem != null && "SKIP_DUPLICATES".equals(mode)) {
                counts[3]++;
                continue;
            }
            UUID qid = null;
            if ("QUESTION".equals(type))
                qid = importQuestion(n.path("question"), chapter, actor, mode, submitForReview, counts);
            UUID id;
            if (existingItem != null) {
                id = existingItem;
                db.update("update content_item set parent_item_id=?,node_type=?,title=coalesce(?,title),number_label=coalesce(?,number_label),display_order=?,metadata=metadata || ?::jsonb,question_id=?,updated_at=now() where id=?",
                        parent, type, n.path("title").asText(null),
                        n.path("numberLabel").asText(n.path("question").path("numberLabel").asText(null)),
                        n.path("displayOrder").asInt(i), json(n.path("metadata")), qid, id);
                counts[4]++;
            } else {
                id = UUID.randomUUID();
                db.update("insert into content_item(id,block_id,parent_item_id,node_type,external_id,title,number_label,display_order,metadata,question_id) values(?,?,?,?,?,?,?,?,?::jsonb,?)",
                        id, block, parent, type, externalId.isBlank() ? null : externalId, n.path("title").asText(null),
                        n.path("numberLabel").asText(n.path("question").path("numberLabel").asText(null)),
                        n.path("displayOrder").asInt(i), json(n.path("metadata")), qid);
                counts[0]++;
            }
            importItems(n.path("children"), block, id, chapter, actor, mode, submitForReview, counts);
        }
    }

    private UUID importQuestion(JsonNode q, UUID chapter, UUID actor, String mode, boolean submitForReview, int[] counts) {
        String ext = q.path("externalId").asText();
        List<UUID> found = db.query("select id from question where external_id=?", (rs, n) -> rs.getObject(1, UUID.class), ext);
        if (!found.isEmpty()) {
            UUID existingId = found.get(0);
            Map<String, Object> existingQuestion = db.queryForObject("select chapter_id,question_type,status from question where id=?", (rs, n) -> Map.of("chapterId", rs.getObject(1, UUID.class), "questionType", rs.getString(2), "status", rs.getString(3)), existingId);
            if (!Objects.equals(existingQuestion.get("chapterId"), chapter))
                throw bad("Question externalId belongs to a different chapter: " + ext);
            if (!Objects.equals(existingQuestion.get("questionType"), q.path("questionType").asText()))
                throw bad("Question type cannot be changed for an existing question: " + ext);
            if ("ARCHIVED".equals(existingQuestion.get("status")))
                throw bad("Archived question cannot be imported as an active block item: " + ext);
            if ("CREATE_ONLY".equals(mode))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Question externalId already exists: " + ext);
            if ("SKIP_DUPLICATES".equals(mode)) {
                counts[2]++;
                return existingId;
            }
        }
        UUID qid = found.isEmpty() ? UUID.randomUUID() : found.get(0);
        String qt = q.path("questionType").asText();
        String lang = q.path("languageCode").asText("bn").trim().toLowerCase(Locale.ROOT);
        if (found.isEmpty())
            db.update("insert into question(id,chapter_id,question_type,status,created_by,external_id,source_label,source_year) values(?,?,?,?,?,?,?,?)",
                    qid, chapter, qt, submitForReview ? "SUBMITTED" : "DRAFT", actor, ext,
                    firstText(q.path("sourceLabel").asText(null), q.path("sourceTag").asText(null)),
                    q.hasNonNull("sourceYear") ? q.path("sourceYear").asInt() : null);
        else
            db.update("update question set source_label=coalesce(?,source_label),source_year=coalesce(?,source_year) where id=?",
                    firstText(q.path("sourceLabel").asText(null), q.path("sourceTag").asText(null)),
                    q.hasNonNull("sourceYear") ? q.path("sourceYear").asInt() : null, qid);
        Integer version = db.queryForObject("select coalesce(max(version_no),0)+1 from question_version where question_id=? and language_code=?", Integer.class, qid, lang);
        UUID vid = UUID.randomUUID();
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("subtype", q.path("subtype").asText("CUSTOM"));
        meta.put("subparts", q.path("subparts"));
        meta.put("finalAnswer", q.path("finalAnswer").asText(""));
        meta.put("topicExternalId", q.path("topicExternalId").asText(""));
        meta.put("situationRef", q.path("situationRef").asText(""));
        meta.put("customMetadata", q.path("metadata"));
        meta.put("sourceTag", q.path("sourceTag").asText(""));
        meta.put("examBoard", q.path("examBoard").isMissingNode() ? q.path("boardYears") : q.path("examBoard"));
        db.update("insert into question_version(id,question_id,version_no,language_code,stem,marks,metadata,created_by) values(?,?,?,?,?,?,?::jsonb,?)", vid, qid, version, lang, q.path("stem").asText(), q.hasNonNull("marks") ? new BigDecimal(q.path("marks").asText()) : null, json(mapper.valueToTree(meta)), actor);
        db.update("update question set current_version_id=?,status=case when status='PUBLISHED' then status else ? end where id=?", vid, submitForReview ? "SUBMITTED" : "DRAFT", qid);
        upsertQuestionLanguageState(qid, lang, vid, submitForReview ? "SUBMITTED" : "DRAFT");
        if (submitForReview && !(found.size() > 0 && "PUBLISHED".equals(db.queryForObject("select status from question where id=?", String.class, qid))))
            db.update("insert into review_task(entity_type,entity_id,status,assigned_to,reviewer_note) select 'QUESTION',?,'OPEN',null,null where not exists(select 1 from review_task where entity_type='QUESTION' and entity_id=? and status='OPEN')", qid, qid);
        String subtype = q.path("subtype").asText("CUSTOM").trim().toUpperCase(Locale.ROOT);
        if (subtype.length() > 80) throw bad("Question subtype cannot exceed 80 characters");
        if (!subtype.isBlank())
            db.update("insert into question_classification(question_id,classification_type,code) values(?,'SUBTYPE',?) on conflict do nothing", qid, subtype);
        for (JsonNode c : q.path("classifications")) {
            String code = c.asText().trim().toUpperCase(Locale.ROOT);
            if (!code.isBlank())
                db.update("insert into question_classification(question_id,classification_type,code) values(?,'CUSTOM',?) on conflict do nothing", qid, code);
        }
        String topicCode = q.path("topicExternalId").asText("");
        if (!topicCode.isBlank()) {
            List<UUID> topicIds = db.query("select id from topic where chapter_id=? and code=? and is_active=true", (rs, n) -> rs.getObject(1, UUID.class), chapter, topicCode);
            if (topicIds.isEmpty()) throw bad("Unknown topicExternalId for this chapter: " + topicCode);
            db.update("insert into question_topic(question_id,topic_id) values(?,?) on conflict do nothing", qid, topicIds.get(0));
        }
        JsonNode opts = q.path("mcqOptions");
        for (int i = 0; opts.isArray() && i < opts.size(); i++) {
            JsonNode o = opts.get(i);
            db.update("insert into mcq_option(question_version_id,option_key,option_text,is_correct,display_order) values(?,?,?,?,?)", vid, o.path("optionKey").asText(), o.path("optionText").asText(), o.path("correct").asBoolean(false), i);
        }
        if (q.hasNonNull("mcqExplanation"))
            db.update("insert into mcq_explanation(question_version_id,language_code,explanation) values(?,?,?)", vid, lang, q.path("mcqExplanation").asText());
        JsonNode tags = q.path("tags");
        for (JsonNode t : tags) {
            String code = t.asText().toUpperCase(Locale.ROOT);
            UUID tid = db.query("select id from tag where code=?", rs -> rs.next() ? rs.getObject(1, UUID.class) : null, code);
            if (tid == null) {
                tid = UUID.randomUUID();
                db.update("insert into tag(id,code,label) values(?,?,?)", tid, code, code);
            }
            db.update("insert into question_tag(question_version_id,tag_id) values(?,?) on conflict do nothing", vid, tid);
        }
        JsonNode boards = q.path("boardYears");
        for (JsonNode by : boards) {
            String code = by.path("boardCode").asText().toUpperCase(Locale.ROOT);
            UUID board = db.query("select id from exam_board where code=?", rs -> rs.next() ? rs.getObject(1, UUID.class) : null, code);
            if (board == null) {
                board = UUID.randomUUID();
                db.update("insert into exam_board(id,code,name) values(?,?,?)", board, code, by.path("boardName").asText(code));
            }
            db.update("insert into question_board_year(question_id,board_id,exam_year,exam_session) values(?,?,?,?) on conflict do nothing", qid, board, by.path("year").asInt(), by.path("session").asText(null));
        }
        JsonNode sol = q.path("solution");
        if (sol.isObject()) importSolution(qid, sol, actor, lang, submitForReview);
        JsonNode translations = q.path("translations");
        if (translations.isArray()) {
            for (JsonNode translation : translations) {
                importTranslationVersion(qid, q, translation, actor, submitForReview);
            }
        }
        if (found.isEmpty()) counts[1]++; else counts[5]++;
        return qid;
    }

    private void upsertQuestionLanguageState(UUID qid, String lang, UUID versionId, String status) {
        db.update("""
            insert into question_language_state(question_id,language_code,current_version_id,status,updated_at)
            values(?,?,?,?,now())
            on conflict(question_id,language_code) do update set
              current_version_id=excluded.current_version_id,
              status=excluded.status,
              updated_at=now()
            """, qid, lang, versionId, status);
    }

    private void importTranslationVersion(UUID qid, JsonNode baseQuestion, JsonNode translation,
                                          UUID actor, boolean submitForReview) {
        String lang = translation.path("languageCode").asText().trim().toLowerCase(Locale.ROOT);
        String stem = translation.path("stem").asText("").trim();
        Integer versionNo = db.queryForObject(
                "select coalesce(max(version_no),0)+1 from question_version where question_id=? and language_code=?",
                Integer.class, qid, lang);
        UUID versionId = UUID.randomUUID();
        Map<String,Object> metadata = new LinkedHashMap<>();
        metadata.put("subtype", baseQuestion.path("subtype").asText("CUSTOM"));
        metadata.put("subparts", translation.has("subparts") ? translation.path("subparts") : baseQuestion.path("subparts"));
        metadata.put("finalAnswer", translation.path("finalAnswer").asText(""));
        metadata.put("topicExternalId", baseQuestion.path("topicExternalId").asText(""));
        metadata.put("situationRef", baseQuestion.path("situationRef").asText(""));
        metadata.put("customMetadata", translation.path("metadata").isObject() ? translation.path("metadata") : baseQuestion.path("metadata"));
        metadata.put("sourceTag", baseQuestion.path("sourceTag").asText(""));
        metadata.put("examBoard", baseQuestion.path("examBoard").isMissingNode() ? baseQuestion.path("boardYears") : baseQuestion.path("examBoard"));
        db.update("insert into question_version(id,question_id,version_no,language_code,stem,marks,metadata,created_by) values(?,?,?,?,?,?,?::jsonb,?)",
                versionId, qid, versionNo, lang, stem,
                translation.hasNonNull("marks") ? new BigDecimal(translation.path("marks").asText()) : baseQuestion.hasNonNull("marks") ? new BigDecimal(baseQuestion.path("marks").asText()) : null,
                json(mapper.valueToTree(metadata)), actor);
        db.update("update question set current_version_id=? where id=?", versionId, qid);
        upsertQuestionLanguageState(qid, lang, versionId, submitForReview ? "SUBMITTED" : "DRAFT");

        JsonNode options = translation.path("mcqOptions");
        for (int i = 0; options.isArray() && i < options.size(); i++) {
            JsonNode option = options.get(i);
            db.update("insert into mcq_option(question_version_id,option_key,option_text,is_correct,display_order) values(?,?,?,?,?)",
                    versionId, option.path("optionKey").asText(), option.path("optionText").asText(),
                    option.path("correct").asBoolean(false), i);
        }
        if (translation.hasNonNull("mcqExplanation"))
            db.update("insert into mcq_explanation(question_version_id,language_code,explanation) values(?,?,?)",
                    versionId, lang, translation.path("mcqExplanation").asText());
        for (JsonNode tag : baseQuestion.path("tags")) {
            String code = tag.asText().toUpperCase(Locale.ROOT);
            UUID tagId = db.query("select id from tag where code=?", rs -> rs.next() ? rs.getObject(1, UUID.class) : null, code);
            if (tagId != null)
                db.update("insert into question_tag(question_version_id,tag_id) values(?,?) on conflict do nothing", versionId, tagId);
        }
        if (translation.path("solution").isObject())
            importSolution(qid, translation.path("solution"), actor, lang, submitForReview);
    }

    private void importSolution(UUID qid, JsonNode sol, UUID actor, String lang, boolean submitForReview) {
        UUID sid = db.query("select id from solution where question_id=?", rs -> rs.next() ? rs.getObject(1, UUID.class) : null, qid);
        if (sid == null) {
            sid = UUID.randomUUID();
            db.update("insert into solution(id,question_id,status,created_by) values(?,?,'DRAFT',?)", sid, qid, actor);
        }
        Integer no = db.queryForObject("select coalesce(max(version_no),0)+1 from solution_version where solution_id=? and language_code=?", Integer.class, sid, lang);
        UUID sv = UUID.randomUUID();
        Map<String, Object> solutionMeta = Map.of("finalAnswer", sol.path("finalAnswer").asText(""));
        db.update("insert into solution_version(id,solution_id,version_no,language_code,summary,metadata,created_by) values(?,?,?,?,?,?::jsonb,?)", sv, sid, no, lang, sol.path("summary").asText(null), json(mapper.valueToTree(solutionMeta)), actor);
        JsonNode steps = sol.path("steps");
        for (int i = 0; steps.isArray() && i < steps.size(); i++) {
            JsonNode st = steps.get(i);
            db.update("insert into solution_step(solution_version_id,step_no,title,body,metadata) values(?,?,?,?,?::jsonb)", sv, i + 1, st.path("title").asText(null), st.path("body").asText(), json(st.path("metadata")));
        }
        db.update("update solution set current_version_id=?,status=case when status='PUBLISHED' then status else ? end where id=?", sv, submitForReview ? "SUBMITTED" : "DRAFT", sid);
        db.update("""
            insert into solution_language_state(solution_id,language_code,current_version_id,status,updated_at)
            values(?,?,?,?,now())
            on conflict(solution_id,language_code) do update set
              current_version_id=excluded.current_version_id,
              status=excluded.status,
              updated_at=now()
            """, sid, lang, sv, submitForReview ? "SUBMITTED" : "DRAFT");
    }

    private String firstText(String first, String second) {
        return first != null && !first.isBlank() ? first : (second != null && !second.isBlank() ? second : null);
    }

    private String sha256(String value) {
        return sha256(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private String sha256(byte[] value) {
        try {
            byte[] d = java.security.MessageDigest.getInstance("SHA-256").digest(value);
            return java.util.HexFormat.of().formatHex(d);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private boolean exists(String sql, Object... args) {
        return Boolean.TRUE.equals(db.queryForObject(sql, Boolean.class, args));
    }

    private Object readJson(String s) {
        try {
            return mapper.readTree(s);
        } catch (Exception e) {
            return Map.of();
        }
    }

    private String json(JsonNode n) {
        return n == null || n.isMissingNode() || n.isNull() ? "{}" : n.toString();
    }

    private String text(JsonNode n, String key, boolean required) {
        String s = n.path(key).asText(null);
        if (required && (s == null || s.isBlank())) throw bad(key + " is required");
        return s == null || s.isBlank() ? null : s;
    }

    private int integer(JsonNode n, String key, int d) {
        return n.path(key).canConvertToInt() ? n.path(key).asInt() : d;
    }

    private UUID uuid(JsonNode n) {
        try {
            return n == null || n.isMissingNode() || n.isNull() || n.asText().isBlank() ? null : UUID.fromString(n.asText());
        } catch (Exception e) {
            return null;
        }
    }

    private Map<String, Object> issue(String path, String code, String message) {
        return Map.of("path", path, "code", code, "message", message);
    }

    private ResponseStatusException bad(String m) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, m);
    }

    private ResponseStatusException notFound(String m) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, m);
    }
}
