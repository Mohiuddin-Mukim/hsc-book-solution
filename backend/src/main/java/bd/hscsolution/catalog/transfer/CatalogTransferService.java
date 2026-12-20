package bd.hscsolution.catalog.transfer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Types;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.*;
import java.util.stream.Collectors;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class CatalogTransferService {
    private static final String FORMAT = "HSC_ACADEMIC_CATALOG_SNAPSHOT";
    private static final int SCHEMA_VERSION = 1;
    private static final List<String> TABLE_ORDER = List.of(
            "subject", "subject_translation", "paper", "book", "book_edition", "chapter", "topic",
            "tag", "exam_board", "question", "question_version", "solution", "solution_version",
            "solution_step", "mcq_option", "mcq_explanation", "content_block", "content_item",
            "question_classification", "question_board_year", "question_topic", "question_tag",
            "question_language_state", "solution_language_state", "question_media_attachment",
            "solution_step_media_attachment"
    );
    private static final Set<String> JSON_COLUMNS = Set.of("metadata");
    private static final Map<String, List<String>> PK = Map.ofEntries(
            Map.entry("subject", List.of("id")), Map.entry("subject_translation", List.of("subject_id", "language_code")),
            Map.entry("paper", List.of("id")), Map.entry("book", List.of("id")), Map.entry("book_edition", List.of("id")),
            Map.entry("chapter", List.of("id")), Map.entry("topic", List.of("id")), Map.entry("tag", List.of("id")),
            Map.entry("exam_board", List.of("id")), Map.entry("question", List.of("id")),
            Map.entry("question_version", List.of("id")), Map.entry("solution", List.of("id")),
            Map.entry("solution_version", List.of("id")), Map.entry("solution_step", List.of("id")),
            Map.entry("mcq_option", List.of("id")), Map.entry("mcq_explanation", List.of("id")),
            Map.entry("content_block", List.of("id")), Map.entry("content_item", List.of("id")),
            Map.entry("question_classification", List.of("id")), Map.entry("question_board_year", List.of("id")),
            Map.entry("question_topic", List.of("question_id", "topic_id")),
            Map.entry("question_tag", List.of("question_version_id", "tag_id")),
            Map.entry("question_language_state", List.of("question_id", "language_code")),
            Map.entry("solution_language_state", List.of("solution_id", "language_code")),
            Map.entry("question_media_attachment", List.of("question_version_id", "media_asset_id")),
            Map.entry("solution_step_media_attachment", List.of("solution_step_id", "media_asset_id"))
    );

    private final JdbcTemplate db;
    private final ObjectMapper mapper;
    private final Map<String, Set<String>> columnCache = new ConcurrentHashMap<>();

    public CatalogTransferService(JdbcTemplate db, ObjectMapper mapper) {
        this.db = db;
        this.mapper = mapper;
    }

    public Map<String, Object> filters(UUID subjectId) {
        List<Map<String, Object>> subjects = db.query("select id,code,name from subject order by display_order,name", (rs, n) -> Map.of(
                "id", rs.getObject("id"), "code", rs.getString("code"), "name", rs.getString("name")));
        List<Map<String, Object>> papers = subjectId == null ? List.of() : db.query(
                "select id,code,name,paper_number from paper where subject_id=? order by display_order,name", (rs, n) -> {
                    Map<String, Object> m = new LinkedHashMap<>(); m.put("id", rs.getObject("id")); m.put("code", rs.getString("code"));
                    m.put("name", rs.getString("name")); m.put("paperNumber", rs.getObject("paper_number")); return m;
                }, subjectId);
        List<String> authors = subjectId == null ? List.of() : db.query(
                "select distinct trim(a.value) from book b cross join lateral (" +
                        "select b.metadata->>'author' as value union all select b.metadata->>'authorName' " +
                        "union all select b.metadata->>'writer' union all " +
                        "select jsonb_array_elements_text(case when jsonb_typeof(b.metadata->'authors')='array' then b.metadata->'authors' else '[]'::jsonb end)" +
                        ") a where b.subject_id=? and a.value is not null and trim(a.value)<>'' order by 1", (rs, n) -> rs.getString(1), subjectId);
        return Map.of("subjects", subjects, "papers", papers, "authors", authors);
    }

    public ObjectNode export(UUID subjectId, UUID paperId, String author) {
        if (subjectId == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a subject before exporting.");
        if (!exists("select exists(select 1 from subject where id=?)", subjectId)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Subject not found");
        if (paperId != null && !exists("select exists(select 1 from paper where id=? and subject_id=?)", paperId, subjectId))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected paper does not belong to the selected subject.");

        String bookFilter = author == null || author.isBlank() ? "" : " and (lower(coalesce(metadata->>'author',''))=lower(" + quoteText(author.trim()) + ")" +
                " or lower(coalesce(metadata->>'authorName',''))=lower(" + quoteText(author.trim()) + ")" +
                " or lower(coalesce(metadata->>'writer',''))=lower(" + quoteText(author.trim()) + ")" +
                " or exists(select 1 from jsonb_array_elements_text(case when jsonb_typeof(metadata->'authors')='array' then metadata->'authors' else '[]'::jsonb end) as authors(author_name) where lower(authors.author_name)=lower(" + quoteText(author.trim()) + ")) )";

        ObjectNode root = mapper.createObjectNode();
        root.put("format", FORMAT); root.put("schemaVersion", SCHEMA_VERSION); root.put("exportedAt", OffsetDateTime.now().toString());
        ObjectNode filters = root.putObject("filters"); filters.put("subjectId", subjectId.toString());
        if (paperId != null) filters.put("paperId", paperId.toString());
        if (author != null && !author.isBlank()) filters.put("author", author.trim());
        filters.put("authorFilterField", "book.metadata.author|authorName|writer|authors");
        root.put("mediaPolicy", "Media binaries are stored outside this JSON. Media asset descriptors are included; re-upload assets or preserve matching media_asset IDs/storage objects in the destination before restoring attachments.");

        ObjectNode tables = root.putObject("tables");
        putRows(tables, "subject", "select to_jsonb(t)::text from subject t where id=?", subjectId);
        putRows(tables, "subject_translation", "select to_jsonb(t)::text from subject_translation t where subject_id=?", subjectId);
        putRows(tables, "paper", "select to_jsonb(t)::text from paper t where subject_id=? and (?::uuid is null or id=?) order by display_order,id", subjectId, paperId, paperId);
        putRows(tables, "book", "select to_jsonb(t)::text from book t where subject_id=? and (?::uuid is null or paper_id=?)" + bookFilter + " order by title,id", subjectId, paperId, paperId);
        putRows(tables, "book_edition", "select to_jsonb(t)::text from book_edition t where book_id in (select id from book where subject_id=? and (?::uuid is null or paper_id=?)" + bookFilter + ") order by book_id,edition_label", subjectId, paperId, paperId);
        putRows(tables, "chapter", "select to_jsonb(t)::text from chapter t where paper_id in (select id from paper where subject_id=? and (?::uuid is null or id=?)) order by paper_id,display_order,id", subjectId, paperId, paperId);
        putRows(tables, "topic", "select to_jsonb(t)::text from topic t where chapter_id in (select id from chapter where paper_id in (select id from paper where subject_id=? and (?::uuid is null or id=?))) order by chapter_id,display_order,id", subjectId, paperId, paperId);
        putRows(tables, "content_block", "select to_jsonb(t)::text from content_block t where chapter_id in (select id from chapter where paper_id in (select id from paper where subject_id=? and (?::uuid is null or id=?))) order by chapter_id,display_order,id", subjectId, paperId, paperId);
        putRows(tables, "content_item", "select to_jsonb(t)::text from content_item t where block_id in (select id from content_block where chapter_id in (select id from chapter where paper_id in (select id from paper where subject_id=? and (?::uuid is null or id=?)))) order by block_id,parent_item_id nulls first,display_order,id", subjectId, paperId, paperId);
        putRows(tables, "question", "select to_jsonb(t)::text from question t where chapter_id in (select id from chapter where paper_id in (select id from paper where subject_id=? and (?::uuid is null or id=?))) order by chapter_id,id", subjectId, paperId, paperId);
        String q = "select id from question where chapter_id in (select id from chapter where paper_id in (select id from paper where subject_id=" + quote(subjectId) + (paperId == null ? "" : " and id=" + quote(paperId)) + "))";
        putRows(tables, "question_version", "select to_jsonb(t)::text from question_version t where question_id in (" + q + ") order by question_id,language_code,version_no,id");
        putRows(tables, "solution", "select to_jsonb(t)::text from solution t where question_id in (" + q + ") order by question_id,id");
        putRows(tables, "solution_version", "select to_jsonb(t)::text from solution_version t where solution_id in (select id from solution where question_id in (" + q + ")) order by solution_id,language_code,version_no,id");
        putRows(tables, "solution_step", "select to_jsonb(t)::text from solution_step t where solution_version_id in (select id from solution_version where solution_id in (select id from solution where question_id in (" + q + "))) order by solution_version_id,step_no,id");
        putRows(tables, "mcq_option", "select to_jsonb(t)::text from mcq_option t where question_version_id in (select id from question_version where question_id in (" + q + ")) order by question_version_id,display_order,id");
        putRows(tables, "mcq_explanation", "select to_jsonb(t)::text from mcq_explanation t where question_version_id in (select id from question_version where question_id in (" + q + ")) order by question_version_id,language_code,id");
        putRows(tables, "question_classification", "select to_jsonb(t)::text from question_classification t where question_id in (" + q + ") order by question_id,classification_type,code");
        putRows(tables, "question_board_year", "select to_jsonb(t)::text from question_board_year t where question_id in (" + q + ") order by question_id,exam_year,id");
        putRows(tables, "exam_board", "select to_jsonb(t)::text from exam_board t where id in (select distinct board_id from question_board_year where question_id in (" + q + ")) order by code");
        putRows(tables, "question_topic", "select to_jsonb(t)::text from question_topic t where question_id in (" + q + ") order by question_id,topic_id");
        putRows(tables, "tag", "select to_jsonb(t)::text from tag t where id in (select distinct tag_id from question_tag where question_version_id in (select id from question_version where question_id in (" + q + "))) order by code");
        putRows(tables, "question_tag", "select to_jsonb(t)::text from question_tag t where question_version_id in (select id from question_version where question_id in (" + q + ")) order by question_version_id,tag_id");
        putRows(tables, "question_language_state", "select to_jsonb(t)::text from question_language_state t where question_id in (" + q + ") order by question_id,language_code");
        putRows(tables, "solution_language_state", "select to_jsonb(t)::text from solution_language_state t where solution_id in (select id from solution where question_id in (" + q + ")) order by solution_id,language_code");
        putRows(tables, "question_media_attachment", "select to_jsonb(t)::text from question_media_attachment t where question_version_id in (select id from question_version where question_id in (" + q + ")) order by question_version_id,display_order");
        putRows(tables, "solution_step_media_attachment", "select to_jsonb(t)::text from solution_step_media_attachment t where solution_step_id in (select id from solution_step where solution_version_id in (select id from solution_version where solution_id in (select id from solution where question_id in (" + q + ")))) order by solution_step_id,display_order");
        putRows(tables, "media_asset", "select to_jsonb(m)::text from media_asset m where id in (" +
                "select media_asset_id from question_media_attachment where question_version_id in (select id from question_version where question_id in (" + q + ")) union " +
                "select media_asset_id from solution_step_media_attachment where solution_step_id in (select id from solution_step where solution_version_id in (select id from solution_version where solution_id in (select id from solution where question_id in (" + q + ")))) union " +
                "select cover_media_asset_id from paper where subject_id=" + quote(subjectId) + " union select cover_media_asset_id from chapter where paper_id in (select id from paper where subject_id=" + quote(subjectId) + (paperId == null ? "" : " and id=" + quote(paperId)) + ") union select cover_media_asset_id from book where subject_id=" + quote(subjectId) + (paperId == null ? "" : " and paper_id=" + quote(paperId)) + ") and id is not null order by id");

        ObjectNode counts = root.putObject("counts");
        tables.fields().forEachRemaining(e -> counts.put(e.getKey(), e.getValue().size()));
        return root;
    }

    public Map<String, Object> validate(JsonNode snapshot) {
        Validation v = validateSnapshot(snapshot);
        Map<String, Object> counts = new LinkedHashMap<>();
        for (String table : TABLE_ORDER) counts.put(table, v.tables.path(table).size());
        counts.put("media_asset", v.tables.path("media_asset").size());
        return Map.of("valid", true, "schemaVersion", SCHEMA_VERSION, "rowCounts", counts,
                "totalRows", counts.values().stream().mapToInt(x -> (Integer) x).sum(),
                "warnings", List.of("Media binaries are not embedded in JSON. Existing media assets must be present in the destination or re-uploaded.",
                        "Creator user IDs are cleared during restore so the dataset can be imported into a different environment."));
    }

    @Transactional
    public Map<String, Object> importSnapshot(JsonNode snapshot, boolean dryRun, UUID actor) {
        Validation v = validateSnapshot(snapshot);
        Map<String, Integer> created = new LinkedHashMap<>(), updated = new LinkedHashMap<>(), skipped = new LinkedHashMap<>();
        for (String table : TABLE_ORDER) { created.put(table, 0); updated.put(table, 0); skipped.put(table, 0); }
        int mediaAssetsMissing = 0;
        int mediaAttachmentsSkipped = 0;
        // Media binaries live in the configured media store and are deliberately not fabricated by a JSON restore.
        Set<String> existingMedia = new HashSet<>(db.query("select id::text from media_asset", (rs, n) -> rs.getString(1)));
        Set<String> includedMedia = idSet(v.tables.path("media_asset"));
        mediaAssetsMissing = (int) includedMedia.stream().filter(id -> !existingMedia.contains(id)).count();
        for (String table : List.of("question_media_attachment", "solution_step_media_attachment")) {
            for (JsonNode attachment : v.tables.path(table))
                if (!existingMedia.contains(attachment.path("media_asset_id").asText())) mediaAttachmentsSkipped++;
        }
        if (dryRun) {
            Map<String, Integer> rowCounts = new LinkedHashMap<>();
            for (String table : TABLE_ORDER) rowCounts.put(table, v.tables.path(table).size());
            rowCounts.put("media_asset", v.tables.path("media_asset").size());
            int totalRows = rowCounts.values().stream().mapToInt(Integer::intValue).sum();
            return Map.ofEntries(Map.entry("dryRun", true), Map.entry("valid", true), Map.entry("created", created),
                    Map.entry("updated", updated), Map.entry("skipped", skipped), Map.entry("rowCounts", rowCounts),
                    Map.entry("totalRows", totalRows), Map.entry("mediaAssetsMissing", mediaAssetsMissing),
                    Map.entry("mediaAttachmentsSkipped", mediaAttachmentsSkipped),
                    Map.entry("warnings", List.of("Media binary files are not included in JSON. Missing destination assets will have their attachment rows skipped.")),
                    Map.entry("message", "Validation passed. No database rows were changed."));
        }

        for (String table : TABLE_ORDER) {
            List<JsonNode> rows = nodes(v.tables.path(table));
            if ("content_item".equals(table)) rows = topologicalItems(rows);
            for (JsonNode original : rows) {
                ObjectNode row = ((ObjectNode) original).deepCopy();
                if (row.has("created_by")) row.putNull("created_by");
                if ("question".equals(table) || "solution".equals(table)) { row.remove("current_version_id"); row.remove("published_version_id"); }
                if ("paper".equals(table) || "book".equals(table) || "chapter".equals(table)) {
                    String cover = row.path("cover_media_asset_id").asText(null);
                    if (cover != null && !existingMedia.contains(cover)) row.putNull("cover_media_asset_id");
                }
                if ("question_media_attachment".equals(table) || "solution_step_media_attachment".equals(table)) {
                    String mediaId = row.path("media_asset_id").asText();
                    if (!existingMedia.contains(mediaId)) { skipped.merge(table, 1, Integer::sum); mediaAttachmentsSkipped++; continue; }
                }
                boolean had = existsByPrimaryKey(table, row);
                int changed = upsert(table, row);
                if (changed == 0) skipped.merge(table, 1, Integer::sum);
                else if (had) updated.merge(table, 1, Integer::sum);
                else created.merge(table, 1, Integer::sum);
            }
        }
        // Restore circular current/published pointers only after all version rows exist.
        restorePointers(v.tables.path("question"), "question", "question");
        restorePointers(v.tables.path("solution"), "solution", "solution");

        if (actor != null) {
            // AuditService is intentionally not required for data correctness; audit row is written directly in this transaction.
            db.update("insert into audit_log(actor_user_id,action,entity_type,entity_id,after_data) values(?,?,?,?,?::jsonb)",
                    actor, "CATALOG_DATASET_IMPORT", "CATALOG_DATASET", null,
                    mapper.valueToTree(Map.of("schemaVersion", SCHEMA_VERSION, "created", created, "updated", updated, "skipped", skipped, "mediaAssetsMissing", mediaAssetsMissing, "mediaAttachmentsSkipped", mediaAttachmentsSkipped)).toString());
        }
        int totalCreated = created.values().stream().mapToInt(Integer::intValue).sum();
        int totalUpdated = updated.values().stream().mapToInt(Integer::intValue).sum();
        int totalSkipped = skipped.values().stream().mapToInt(Integer::intValue).sum();
        return Map.ofEntries(Map.entry("dryRun", false), Map.entry("valid", true), Map.entry("created", created),
                Map.entry("updated", updated), Map.entry("skipped", skipped), Map.entry("totalCreated", totalCreated),
                Map.entry("totalUpdated", totalUpdated), Map.entry("totalSkipped", totalSkipped),
                Map.entry("mediaAssetsMissing", mediaAssetsMissing), Map.entry("mediaAttachmentsSkipped", mediaAttachmentsSkipped),
                Map.entry("message", "Dataset restored. Review the media warning and verify the imported subject before deployment."));
    }

    private Validation validateSnapshot(JsonNode snapshot) {
        if (snapshot == null || !snapshot.isObject()) throw bad("JSON root must be an object.");
        if (!FORMAT.equals(snapshot.path("format").asText())) throw bad("Unsupported JSON format. Expected " + FORMAT + ".");
        if (snapshot.path("schemaVersion").asInt(-1) != SCHEMA_VERSION) throw bad("Unsupported schemaVersion. Expected 1.");
        JsonNode tables = snapshot.path("tables");
        if (!tables.isObject()) throw bad("tables object is required.");
        for (String table : TABLE_ORDER) if (!tables.path(table).isArray()) throw bad("tables." + table + " must be an array.");
        if (!tables.path("media_asset").isArray()) throw bad("tables.media_asset must be an array.");
        if (!tables.path("subject").isArray() || tables.path("subject").size() != 1) throw bad("A snapshot must contain exactly one subject.");
        Map<String, Set<String>> ids = new HashMap<>();
        for (String table : TABLE_ORDER) {
            Set<String> seen = new HashSet<>();
            for (JsonNode row : tables.path(table)) {
                if (!row.isObject()) throw bad(table + " rows must be JSON objects.");
                for (String key : PK.get(table)) {
                    if (!row.hasNonNull(key)) throw bad("Missing primary-key field " + table + "." + key + ".");
                    if (key.equals("id") || key.endsWith("_id")) {
                        try { UUID.fromString(row.path(key).asText()); } catch (Exception e) { throw bad("Invalid UUID in " + table + "." + key + "."); }
                    }
                }
                JsonNode id = row.get("id");
                if (id != null && !id.isNull() && !seen.add(id.asText())) throw bad("Duplicate id " + id.asText() + " in " + table + ".");
            }
            ids.put(table, seen);
        }
        String subjectId = tables.path("subject").get(0).path("id").asText();
        Set<String> languages = new HashSet<>(db.query("select code from language", (rs, n) -> rs.getString(1)));
        for (JsonNode r : tables.path("subject_translation")) {
            require(ids.get("subject"), r.path("subject_id").asText(), "subject_translation.subject_id");
            if (!languages.contains(r.path("language_code").asText())) throw bad("Unsupported subject translation language: " + r.path("language_code").asText());
        }
        for (JsonNode r : tables.path("paper")) { if (r.hasNonNull("subject_id")) require(ids.get("subject"), r.path("subject_id").asText(), "paper.subject_id"); }
        for (JsonNode r : tables.path("book")) { require(ids.get("subject"), r.path("subject_id").asText(), "book.subject_id"); if (r.hasNonNull("paper_id")) require(ids.get("paper"), r.path("paper_id").asText(), "book.paper_id"); }
        for (JsonNode r : tables.path("book_edition")) require(ids.get("book"), r.path("book_id").asText(), "book_edition.book_id");
        for (JsonNode r : tables.path("chapter")) require(ids.get("paper"), r.path("paper_id").asText(), "chapter.paper_id");
        for (JsonNode r : tables.path("topic")) require(ids.get("chapter"), r.path("chapter_id").asText(), "topic.chapter_id");
        for (JsonNode r : tables.path("content_block")) require(ids.get("chapter"), r.path("chapter_id").asText(), "content_block.chapter_id");
        for (JsonNode r : tables.path("question")) require(ids.get("chapter"), r.path("chapter_id").asText(), "question.chapter_id");
        for (JsonNode r : tables.path("question_version")) {
            require(ids.get("question"), r.path("question_id").asText(), "question_version.question_id");
            if (!languages.contains(r.path("language_code").asText())) throw bad("Unsupported question version language: " + r.path("language_code").asText());
        }
        for (JsonNode r : tables.path("solution")) require(ids.get("question"), r.path("question_id").asText(), "solution.question_id");
        for (JsonNode r : tables.path("solution_version")) {
            require(ids.get("solution"), r.path("solution_id").asText(), "solution_version.solution_id");
            if (!languages.contains(r.path("language_code").asText())) throw bad("Unsupported solution version language: " + r.path("language_code").asText());
        }
        for (JsonNode r : tables.path("solution_step")) require(ids.get("solution_version"), r.path("solution_version_id").asText(), "solution_step.solution_version_id");
        for (JsonNode r : tables.path("mcq_option")) require(ids.get("question_version"), r.path("question_version_id").asText(), "mcq_option.question_version_id");
        for (JsonNode r : tables.path("mcq_explanation")) require(ids.get("question_version"), r.path("question_version_id").asText(), "mcq_explanation.question_version_id");
        for (JsonNode r : tables.path("question_classification")) require(ids.get("question"), r.path("question_id").asText(), "question_classification.question_id");
        for (JsonNode r : tables.path("question_board_year")) { require(ids.get("question"), r.path("question_id").asText(), "question_board_year.question_id"); require(ids.get("exam_board"), r.path("board_id").asText(), "question_board_year.board_id"); }
        for (JsonNode r : tables.path("question_topic")) { require(ids.get("question"), r.path("question_id").asText(), "question_topic.question_id"); require(ids.get("topic"), r.path("topic_id").asText(), "question_topic.topic_id"); }
        for (JsonNode r : tables.path("question_tag")) { require(ids.get("question_version"), r.path("question_version_id").asText(), "question_tag.question_version_id"); require(ids.get("tag"), r.path("tag_id").asText(), "question_tag.tag_id"); }
        for (JsonNode r : tables.path("question_language_state")) require(ids.get("question"), r.path("question_id").asText(), "question_language_state.question_id");
        for (JsonNode r : tables.path("solution_language_state")) require(ids.get("solution"), r.path("solution_id").asText(), "solution_language_state.solution_id");
        for (JsonNode r : tables.path("content_item")) {
            require(ids.get("content_block"), r.path("block_id").asText(), "content_item.block_id");
            if (r.hasNonNull("question_id")) require(ids.get("question"), r.path("question_id").asText(), "content_item.question_id");
            if ("QUESTION".equals(r.path("node_type").asText()) && !r.hasNonNull("question_id")) throw bad("QUESTION content_item must reference question_id.");
        }
        Map<String, JsonNode> questionVersions = nodeMap(tables.path("question_version"));
        Map<String, JsonNode> solutionVersions = nodeMap(tables.path("solution_version"));
        for (JsonNode r : tables.path("question_language_state")) {
            require(ids.get("question"), r.path("question_id").asText(), "question_language_state.question_id");
            if (r.hasNonNull("current_version_id")) {
                String versionId = r.path("current_version_id").asText(); require(ids.get("question_version"), versionId, "question_language_state.current_version_id");
                assertOwnerAndLanguage(questionVersions.get(versionId), r.path("question_id").asText(), r.path("language_code").asText(), "question_language_state.current_version_id");
            }
            if (r.hasNonNull("published_version_id")) {
                String versionId = r.path("published_version_id").asText(); require(ids.get("question_version"), versionId, "question_language_state.published_version_id");
                assertOwnerAndLanguage(questionVersions.get(versionId), r.path("question_id").asText(), r.path("language_code").asText(), "question_language_state.published_version_id");
            }
        }
        for (JsonNode r : tables.path("solution_language_state")) {
            require(ids.get("solution"), r.path("solution_id").asText(), "solution_language_state.solution_id");
            if (r.hasNonNull("current_version_id")) {
                String versionId = r.path("current_version_id").asText(); require(ids.get("solution_version"), versionId, "solution_language_state.current_version_id");
                assertOwnerAndLanguage(solutionVersions.get(versionId), r.path("solution_id").asText(), r.path("language_code").asText(), "solution_language_state.current_version_id");
            }
            if (r.hasNonNull("published_version_id")) {
                String versionId = r.path("published_version_id").asText(); require(ids.get("solution_version"), versionId, "solution_language_state.published_version_id");
                assertOwnerAndLanguage(solutionVersions.get(versionId), r.path("solution_id").asText(), r.path("language_code").asText(), "solution_language_state.published_version_id");
            }
        }
        for (JsonNode r : tables.path("question")) {
            if (r.hasNonNull("current_version_id")) { String versionId = r.path("current_version_id").asText(); require(ids.get("question_version"), versionId, "question.current_version_id"); if (!r.path("id").asText().equals(questionVersions.get(versionId).path("question_id").asText())) throw bad("question.current_version_id points to another question."); }
            if (r.hasNonNull("published_version_id")) { String versionId = r.path("published_version_id").asText(); require(ids.get("question_version"), versionId, "question.published_version_id"); if (!r.path("id").asText().equals(questionVersions.get(versionId).path("question_id").asText())) throw bad("question.published_version_id points to another question."); }
        }
        for (JsonNode r : tables.path("solution")) {
            if (r.hasNonNull("current_version_id")) { String versionId = r.path("current_version_id").asText(); require(ids.get("solution_version"), versionId, "solution.current_version_id"); if (!r.path("id").asText().equals(solutionVersions.get(versionId).path("solution_id").asText())) throw bad("solution.current_version_id points to another solution."); }
            if (r.hasNonNull("published_version_id")) { String versionId = r.path("published_version_id").asText(); require(ids.get("solution_version"), versionId, "solution.published_version_id"); if (!r.path("id").asText().equals(solutionVersions.get(versionId).path("solution_id").asText())) throw bad("solution.published_version_id points to another solution."); }
        }
        for (JsonNode r : tables.path("question_media_attachment")) require(ids.get("question_version"), r.path("question_version_id").asText(), "question_media_attachment.question_version_id");
        for (JsonNode r : tables.path("solution_step_media_attachment")) require(ids.get("solution_step"), r.path("solution_step_id").asText(), "solution_step_media_attachment.solution_step_id");
        if (snapshot.path("filters").hasNonNull("subjectId") && !subjectId.equals(snapshot.path("filters").path("subjectId").asText())) throw bad("filters.subjectId does not match the exported subject.");
        // Validate nested block item parent graphs during dry-run too, not only during commit.
        topologicalItems(nodes(tables.path("content_item")));
        return new Validation(tables);
    }

    private void restorePointers(JsonNode rows, String table, String ignored) {
        for (JsonNode row : rows) {
            String id = row.path("id").asText();
            String current = row.path("current_version_id").isNull() ? null : row.path("current_version_id").asText();
            String published = row.path("published_version_id").isNull() ? null : row.path("published_version_id").asText();
            if ("question".equals(table)) db.update("update question set current_version_id=?::uuid,published_version_id=?::uuid where id=?::uuid", current, published, id);
            else db.update("update solution set current_version_id=?::uuid,published_version_id=?::uuid where id=?::uuid", current, published, id);
        }
    }

    private int upsert(String table, ObjectNode row) {
        Set<String> allowed = columns(table);
        List<String> names = new ArrayList<>();
        row.fieldNames().forEachRemaining(name -> {
            if (!allowed.contains(name)) throw bad("Unknown field " + table + "." + name + ". This JSON may come from a different schema version.");
            names.add(name);
        });
        if (names.isEmpty()) return 0;
        Collections.sort(names);
        List<String> keys = PK.get(table);
        String cols = names.stream().map(CatalogTransferService::ident).collect(Collectors.joining(","));
        String marks = names.stream().map(n -> JSON_COLUMNS.contains(n) ? "?::jsonb" : "?").collect(Collectors.joining(","));
        List<String> updateNames = names.stream().filter(n -> !keys.contains(n)).toList();
        String conflict = keys.stream().map(CatalogTransferService::ident).collect(Collectors.joining(","));
        String clause;
        if (updateNames.isEmpty()) clause = " on conflict (" + conflict + ") do nothing";
        else {
            String set = updateNames.stream().map(n -> ident(n) + "=excluded." + ident(n)).collect(Collectors.joining(","));
            String diff = updateNames.stream().map(n -> ident(table) + "." + ident(n) + " is distinct from excluded." + ident(n)).collect(Collectors.joining(" or "));
            clause = " on conflict (" + conflict + ") do update set " + set + " where " + diff;
        }
        String sql = "insert into " + ident(table) + " (" + cols + ") values (" + marks + ")" + clause;
        Object[] args = new Object[names.size()]; int[] types = new int[names.size()];
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i); JsonNode value = row.get(name);
            if (value == null || value.isNull()) { args[i] = null; types[i] = Types.NULL; }
            else if (JSON_COLUMNS.contains(name) && value.isContainerNode()) { args[i] = value.toString(); types[i] = Types.VARCHAR; }
            else if (name.equals("id") || name.endsWith("_id") || name.equals("created_by")) { args[i] = UUID.fromString(value.asText()); types[i] = Types.OTHER; }
            else if (name.endsWith("_at") || name.equals("generated_at") || name.equals("last_seen_at")) {
                args[i] = OffsetDateTime.parse(value.asText()); types[i] = Types.TIMESTAMP_WITH_TIMEZONE;
            } else if (value.isBoolean()) { args[i] = value.asBoolean(); types[i] = Types.BOOLEAN; }
            else if (value.isIntegralNumber()) { args[i] = BigDecimal.valueOf(value.asLong()); types[i] = Types.NUMERIC; }
            else if (value.isNumber()) { args[i] = value.decimalValue(); types[i] = Types.NUMERIC; }
            else { args[i] = value.asText(); types[i] = Types.VARCHAR; }
        }
        return db.update(sql, args, types);
    }

    private Set<String> columns(String table) {
        return columnCache.computeIfAbsent(table, key -> new HashSet<>(db.query(
                "select column_name from information_schema.columns where table_schema=current_schema() and table_name=?",
                (rs, n) -> rs.getString(1), key)));
    }

    private boolean existsByPrimaryKey(String table, ObjectNode row) {
        List<String> keys = PK.get(table);
        if (keys == null || keys.stream().anyMatch(k -> !row.hasNonNull(k))) return false;
        String where = keys.stream().map(k -> ident(k) + "=?").collect(Collectors.joining(" and "));
        Object[] args = keys.stream().map(k -> {
            String value = row.path(k).asText();
            return (k.equals("id") || k.endsWith("_id")) ? UUID.fromString(value) : value;
        }).toArray();
        return exists("select exists(select 1 from " + ident(table) + " where " + where + ")", args);
    }

    private List<JsonNode> topologicalItems(List<JsonNode> input) {
        Map<String, JsonNode> byId = input.stream().collect(Collectors.toMap(x -> x.path("id").asText(), x -> x));
        Map<String, Integer> depth = new HashMap<>();
        for (String id : byId.keySet()) depthOf(id, byId, depth, new HashSet<>());
        return input.stream().sorted(Comparator.comparingInt(x -> depth.get(x.path("id").asText()))).toList();
    }
    private int depthOf(String id, Map<String, JsonNode> rows, Map<String, Integer> memo, Set<String> path) {
        if (memo.containsKey(id)) return memo.get(id);
        if (!path.add(id)) throw bad("content_item parent cycle detected at " + id);
        JsonNode row = rows.get(id); String parent = row.path("parent_item_id").asText(null);
        int d = 0;
        if (parent != null && !parent.isBlank() && !"null".equals(parent)) {
            if (!rows.containsKey(parent)) throw bad("content_item parent_item_id is missing from the snapshot: " + parent);
            if (!rows.get(parent).path("block_id").asText().equals(row.path("block_id").asText())) throw bad("content_item parent must belong to the same block.");
            d = depthOf(parent, rows, memo, path) + 1;
        }
        path.remove(id); memo.put(id, d); return d;
    }

    private void putRows(ObjectNode target, String key, String sql, Object... args) {
        ArrayNode arr = target.putArray(key);
        db.query(sql, rs -> { while (rs.next()) { try { arr.add(mapper.readTree(rs.getString(1))); } catch (Exception e) { throw new IllegalStateException("Unable to serialize " + key, e); } } }, args);
    }
    private boolean exists(String sql, Object... args) { Boolean b = db.queryForObject(sql, Boolean.class, args); return Boolean.TRUE.equals(b); }
    private static void require(Set<String> ids, String value, String field) { if (value == null || !ids.contains(value)) throw bad("Missing relationship " + field + " -> " + value); }
    private static Map<String, JsonNode> nodeMap(JsonNode rows) {
        Map<String, JsonNode> out = new HashMap<>();
        rows.forEach(row -> out.put(row.path("id").asText(), row));
        return out;
    }
    private static void assertOwnerAndLanguage(JsonNode version, String ownerId, String language, String field) {
        if (version == null || !ownerId.equals(version.path(version.has("question_id") ? "question_id" : "solution_id").asText())
                || !language.equalsIgnoreCase(version.path("language_code").asText()))
            throw bad(field + " must reference a version of the same owner and language.");
    }
    private static List<JsonNode> nodes(JsonNode a) { List<JsonNode> out = new ArrayList<>(); a.forEach(out::add); return out; }
    private static Set<String> idSet(JsonNode a) { Set<String> out = new HashSet<>(); if (a.isArray()) a.forEach(x -> out.add(x.path("id").asText())); return out; }
    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
    private static String ident(String s) { if (!s.matches("[a-z_][a-z0-9_]*")) throw bad("Invalid identifier"); return "\"" + s + "\""; }
    private static String quote(UUID id) { return "'" + id + "'::uuid"; }
    private static String quoteText(String value) { return "'" + value.replace("'", "''") + "'"; }
    private record Validation(JsonNode tables) {}
}
