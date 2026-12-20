package bd.hscsolution.content;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class StudentChapterContentService {
    private final JdbcTemplate db;
    private final ObjectMapper mapper;

    public StudentChapterContentService(JdbcTemplate db, ObjectMapper mapper) {
        this.db = db;
        this.mapper = mapper;
    }

    public Map<String, Object> chapter(UUID chapterId, String language) {
        String titleColumn = "en".equals(normalizeLang(language)) ? "title_en" : "title_bn";
        Map<String, Object> chapter = db.query(
                "select c.id,c.code,coalesce(nullif(btrim(c." + titleColumn + "),''),'') title,c.title_en,c.title_bn,c.display_order,p.id paper_id,p.code paper_code,p.name paper_name," +
                        "p.cover_media_asset_id paper_cover_media_asset_id,c.cover_media_asset_id chapter_cover_media_asset_id," +
                        "s.code subject_code,s.name subject_name from chapter c join paper p on p.id=c.paper_id " +
                        "join subject s on s.id=p.subject_id where c.id=? and c.is_active=true",
                rs -> {
                    if (!rs.next())
                        throw new org.springframework.web.server.ResponseStatusException(
                                org.springframework.http.HttpStatus.NOT_FOUND, "Chapter not found");
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getObject("id"));
                    m.put("code", rs.getString("code"));
                    m.put("title", rs.getString("title"));
                    m.put("titleEn", rs.getString("title_en"));
                    m.put("titleBn", rs.getString("title_bn"));
                    m.put("displayOrder", rs.getInt("display_order"));
                    m.put("paperId", rs.getObject("paper_id"));
                    m.put("paperCode", rs.getString("paper_code"));
                    m.put("paperName", rs.getString("paper_name"));
                    m.put("paperCoverMediaAssetId", rs.getObject("paper_cover_media_asset_id"));
                    m.put("chapterCoverMediaAssetId", rs.getObject("chapter_cover_media_asset_id"));
                    m.put("subjectCode", rs.getString("subject_code"));
                    m.put("subjectName", rs.getString("subject_name"));
                    return m;
                }, chapterId);

        String preferred = normalizeLang(language);
        List<Map<String, Object>> blocks = db.query(
                "select id,external_id,block_type,coalesce(nullif(btrim(" + titleColumn + "),''),'') title,title_en,title_bn,number_label,display_order,metadata " +
                        "from content_block where chapter_id=? and status='PUBLISHED' order by display_order,id",
                (rs, n) -> {
                    UUID block = rs.getObject("id", UUID.class);
                    Map<String, Object> b = new LinkedHashMap<>();
                    b.put("id", block);
                    b.put("externalId", rs.getString("external_id"));
                    b.put("blockType", rs.getString("block_type"));
                    b.put("title", rs.getString("title"));
                    b.put("titleEn", rs.getString("title_en"));
                    b.put("titleBn", rs.getString("title_bn"));
                    b.put("numberLabel", rs.getString("number_label"));
                    b.put("displayOrder", rs.getInt("display_order"));
                    b.put("metadata", json(rs.getString("metadata")));
                    b.put("items", items(block, preferred));
                    return b;
                }, chapterId);
        blocks.sort((a, b) -> {
            int c = naturalCompare(naturalSortValue(a), naturalSortValue(b));
            if (c != 0) return c;
            return Integer.compare(((Number) a.get("displayOrder")).intValue(),
                    ((Number) b.get("displayOrder")).intValue());
        });

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("chapter", chapter);
        out.put("sequenceMode", "BOOK_SEQUENCE");
        out.put("requestedLanguage", preferred);
        out.put("blocks", blocks);
        return out;
    }

    public List<Map<String, Object>> practice(UUID chapterId, String type, String classification,
                                              String boardCode, Integer year, String language) {
        String preferred = normalizeLang(language);
        // Any published language counts
        String sql = "select distinct q.id from question q where q.chapter_id=? and q.status<>'ARCHIVED' " +
                "and (exists(select 1 from question_language_state qls where qls.question_id=q.id and qls.published_version_id is not null) " +
                "or exists(select 1 from question_version qv where qv.id=q.published_version_id and q.status='PUBLISHED')) " +
                "and (? is null or q.question_type=?) " +
                "and (? is null or exists(select 1 from question_classification qc where qc.question_id=q.id and qc.code=?)) " +
                "and (? is null or exists(select 1 from question_board_year qby join exam_board eb on eb.id=qby.board_id where qby.question_id=q.id and eb.code=?)) " +
                "and (? is null or exists(select 1 from question_board_year qby where qby.question_id=q.id and qby.exam_year=?)) " +
                "order by q.id limit 200";
        List<UUID> ids = db.query(sql, (rs, n) -> rs.getObject(1, UUID.class),
                chapterId, type, type, classification, classification, boardCode, boardCode, year, year);
        Map<UUID, Map<String, Object>> previews = questionPreviews(ids, preferred);
        return ids.stream().map(previews::get).filter(Objects::nonNull).toList();
    }

    private List<Map<String, Object>> items(UUID block, String preferredLang) {
        List<Map<String, Object>> all = db.query(
                "select id,parent_item_id,node_type,external_id,coalesce(nullif(btrim(" + ("en".equals(normalizeLang(preferredLang)) ? "title_en" : "title_bn") + "),''),'') title,title_en,title_bn,number_label,display_order,metadata,question_id " +
                        "from content_item where block_id=? order by display_order,id",
                (rs, n) -> {
                    Map<String, Object> x = new LinkedHashMap<>();
                    x.put("id", rs.getObject("id"));
                    x.put("parentItemId", rs.getObject("parent_item_id"));
                    x.put("nodeType", rs.getString("node_type"));
                    x.put("externalId", rs.getString("external_id"));
                    x.put("title", rs.getString("title"));
                    x.put("titleEn", rs.getString("title_en"));
                    x.put("titleBn", rs.getString("title_bn"));
                    x.put("numberLabel", rs.getString("number_label"));
                    x.put("displayOrder", rs.getInt("display_order"));
                    x.put("metadata", json(rs.getString("metadata")));
                    UUID qid = rs.getObject("question_id", UUID.class);
                    x.put("questionId", qid);
                    x.put("question", null);
                    x.put("children", new ArrayList<Map<String, Object>>());
                    return x;
                }, block);

        List<UUID> questionIds = all.stream()
                .filter(item -> "QUESTION".equals(item.get("nodeType")) && item.get("questionId") != null)
                .map(item -> (UUID) item.get("questionId")).distinct().toList();
        Map<UUID, Map<String, Object>> previews = questionPreviews(questionIds, preferredLang);

        Map<UUID, Map<String, Object>> map = new LinkedHashMap<>();
        for (Map<String, Object> item : all) {
            UUID qid = (UUID) item.get("questionId");
            if (qid != null) item.put("question", previews.get(qid));
            map.put((UUID) item.get("id"), item);
        }

        List<Map<String, Object>> roots = new ArrayList<>();
        for (Map<String, Object> item : all) {
            // Drop only if NO published version in any language
            if ("QUESTION".equals(item.get("nodeType")) && item.get("question") == null) continue;
            UUID parent = (UUID) item.get("parentItemId");
            if (parent == null) roots.add(item);
            else if (map.containsKey(parent)) {
                ((List<Map<String, Object>>) map.get(parent).get("children")).add(item);
            }
        }
        return roots;
    }

    /**
     * Lightweight, batched reader-list projection. The detail endpoint loads options,
     * explanations, media and solutions only after a learner opens a question.
     * This prevents one chapter request from issuing dozens of queries per question.
     */
    private Map<UUID, Map<String, Object>> questionPreviews(List<UUID> ids, String preferredLang) {
        if (ids == null || ids.isEmpty()) return Map.of();
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        String sql = """
            select q.id,q.chapter_id,c.code chapter_code,q.question_type,q.difficulty,
                   coalesce(nullif(btrim(q.source_label), ''), nullif(btrim(src.board_name), ''), src.board_code) source_label,
                   coalesce(q.source_year, src.exam_year) source_year,
                   qv.id published_version_id,qv.version_no,qv.language_code,qv.stem,qv.marks
            from question q
            join chapter c on c.id=q.chapter_id
            join question_version qv on qv.id=coalesce(
                (select qls.published_version_id from question_language_state qls
                 where qls.question_id=q.id and qls.published_version_id is not null
                 order by case when qls.language_code=? then 0 when qls.language_code='en' then 1
                               when qls.language_code='bn' then 2 else 3 end, qls.language_code
                 limit 1),
                (select q.published_version_id where q.status='PUBLISHED')
            )
            left join lateral (
                select eb.name as board_name, eb.code as board_code, qby.exam_year
                from question_board_year qby join exam_board eb on eb.id=qby.board_id
                where qby.question_id=q.id order by qby.exam_year desc, eb.code limit 1
            ) src on true
            where q.id in (%s) and q.status<>'ARCHIVED'
            """.formatted(placeholders);
        List<Object> args = new ArrayList<>();
        args.add(normalizeLang(preferredLang));
        args.addAll(ids);
        Map<UUID, Map<String, Object>> result = new LinkedHashMap<>();
        db.query(sql, rs -> {
            UUID id = rs.getObject("id", UUID.class);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", id);
            row.put("chapterId", rs.getObject("chapter_id"));
            row.put("chapterCode", rs.getString("chapter_code"));
            row.put("questionType", rs.getString("question_type"));
            row.put("difficulty", rs.getString("difficulty"));
            row.put("sourceLabel", rs.getString("source_label"));
            row.put("sourceYear", rs.getObject("source_year", Integer.class));
            row.put("publishedVersionId", rs.getObject("published_version_id"));
            row.put("versionNo", rs.getInt("version_no"));
            row.put("languageCode", rs.getString("language_code"));
            row.put("stem", rs.getString("stem"));
            row.put("marks", rs.getBigDecimal("marks"));
            result.put(id, row);
        }, args.toArray());
        return result;
    }

    private Map<String, Object> question(UUID id, String preferredLang) {
        String preferred = normalizeLang(preferredLang);
        ResolvedVersion resolved = resolvePublishedVersion(id, preferred);
        if (resolved == null) return null;

        var rows = db.query("""
            select q.id,q.chapter_id,c.code chapter_code,q.question_type,q.difficulty,
                   coalesce(nullif(btrim(q.source_label), ''), nullif(btrim(src.board_name), ''), src.board_code) as source_label,
                   coalesce(q.source_year, src.exam_year) as source_year,
                   qv.id published_version_id,qv.version_no,qv.language_code,qv.stem,qv.marks,qv.metadata
            from question q
            join chapter c on c.id=q.chapter_id
            join question_version qv on qv.id=?
            left join lateral (
                select eb.name as board_name, eb.code as board_code, qby.exam_year
                from question_board_year qby
                join exam_board eb on eb.id=qby.board_id
                where qby.question_id=q.id
                order by qby.exam_year desc, eb.code
                limit 1
            ) src on true
            where q.id=? and q.status<>'ARCHIVED'
            """, (rs, n) -> {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("id", rs.getObject("id"));
            x.put("chapterId", rs.getObject("chapter_id"));
            x.put("chapterCode", rs.getString("chapter_code"));
            x.put("questionType", rs.getString("question_type"));
            x.put("difficulty", rs.getString("difficulty"));
            x.put("sourceLabel", rs.getString("source_label"));
            x.put("sourceYear", rs.getObject("source_year", Integer.class));
            x.put("publishedVersionId", rs.getObject("published_version_id"));
            x.put("versionNo", rs.getInt("version_no"));
            x.put("languageCode", rs.getString("language_code"));
            x.put("stem", rs.getString("stem"));
            x.put("marks", rs.getBigDecimal("marks"));
            x.put("metadata", json(rs.getString("metadata")));
            return x;
        }, resolved.versionId(), id);

        if (rows.isEmpty()) return null;

        Map<String, Object> q = rows.get(0);
        UUID version = resolved.versionId();
        List<String> available = availableLanguages(id);
        boolean preferredAvailable = available.stream().anyMatch(l -> l.equalsIgnoreCase(preferred));

        q.put("requestedLanguage", preferred);
        q.put("resolvedLanguage", resolved.languageCode());
        q.put("preferredAvailable", preferredAvailable);
        q.put("availableLanguages", available);
        q.put("isFallback", !resolved.languageCode().equalsIgnoreCase(preferred));
        if (!preferredAvailable) {
            q.put("missingVersionMessage", preferred.equals("bn")
                    ? "এই প্রশ্নের বাংলা ভার্সন এখনও আপলোড করা হয়নি"
                    : "This question version is not uploaded yet");
        }

        q.put("mcqOptions", db.query(
                "select option_key,option_text,is_correct,display_order from mcq_option where question_version_id=? order by display_order",
                (rs, n) -> Map.of("optionKey", rs.getString(1), "optionText", rs.getString(2),
                        "correct", rs.getBoolean(3), "displayOrder", rs.getInt(4)), version));
        q.put("mcqExplanation", db.query(
                "select explanation from mcq_explanation where question_version_id=? and language_code=?",
                rs -> rs.next() ? rs.getString(1) : null, version, resolved.languageCode()));
        q.put("media", mediaForQuestion(version));
        q.put("boardYears", db.query(
                "select eb.code board_code,eb.name board_name,qby.exam_year,qby.exam_session from question_board_year qby " +
                        "join exam_board eb on eb.id=qby.board_id where qby.question_id=? order by qby.exam_year,eb.code",
                (rs, n) -> Map.of("boardCode", rs.getString("board_code"), "boardName", rs.getString("board_name"),
                        "year", rs.getInt("exam_year"), "session", Objects.toString(rs.getString("exam_session"), "")), id));
        q.put("classifications", db.query(
                "select classification_type,code from question_classification where question_id=? order by classification_type,code",
                (rs, n) -> Map.of("type", rs.getString(1), "code", rs.getString(2)), id));
        q.put("tags", db.query(
                "select t.code,t.label from question_tag qt join tag t on t.id=qt.tag_id where qt.question_version_id=? order by t.code",
                (rs, n) -> Map.of("code", rs.getString(1), "label", rs.getString(2)), version));
        q.put("topics", db.query(
                "select t.id,t.code,t.title from question_topic qt join topic t on t.id=qt.topic_id where qt.question_id=? order by t.display_order",
                (rs, n) -> Map.of("id", rs.getObject(1), "code", rs.getString(2), "title", rs.getString(3)), id));
        q.put("solution", solution(id, resolved.languageCode(), preferred));
        return q;
    }

    private record ResolvedVersion(UUID versionId, String languageCode) {}

    private ResolvedVersion resolvePublishedVersion(UUID questionId, String preferred) {
        // 1) preferred language_state
        ResolvedVersion fromState = db.query("""
            select published_version_id, language_code from question_language_state
            where question_id=? and language_code=? and published_version_id is not null
            """, rs -> rs.next() ? new ResolvedVersion(rs.getObject(1, UUID.class), rs.getString(2)) : null,
                questionId, preferred);
        if (fromState != null) return fromState;

        // 2) legacy pointer matching preferred
        ResolvedVersion legacyPreferred = db.query("""
            select qv.id, qv.language_code from question q
            join question_version qv on qv.id=q.published_version_id
            where q.id=? and q.status='PUBLISHED' and qv.language_code=?
            """, rs -> rs.next() ? new ResolvedVersion(rs.getObject(1, UUID.class), rs.getString(2)) : null,
                questionId, preferred);
        if (legacyPreferred != null) return legacyPreferred;

        // 3) any language_state (prefer en then bn)
        ResolvedVersion anyState = db.query("""
            select published_version_id, language_code from question_language_state
            where question_id=? and published_version_id is not null
            order by case when language_code='en' then 0 when language_code='bn' then 1 else 2 end, language_code
            limit 1
            """, rs -> rs.next() ? new ResolvedVersion(rs.getObject(1, UUID.class), rs.getString(2)) : null,
                questionId);
        if (anyState != null) return anyState;

        // 4) legacy published_version_id any language
        return db.query("""
            select qv.id, qv.language_code from question q
            join question_version qv on qv.id=q.published_version_id
            where q.id=? and q.status='PUBLISHED'
            """, rs -> rs.next() ? new ResolvedVersion(rs.getObject(1, UUID.class), rs.getString(2)) : null,
                questionId);
    }

    private List<String> availableLanguages(UUID questionId) {
        LinkedHashSet<String> langs = new LinkedHashSet<>();
        db.query("select language_code from question_language_state where question_id=? and published_version_id is not null order by language_code",
                (rs, n) -> { langs.add(rs.getString(1).toLowerCase(Locale.ROOT)); return null; }, questionId);
        db.query("""
            select qv.language_code from question q
            join question_version qv on qv.id=q.published_version_id
            where q.id=? and q.status='PUBLISHED'
            """, (rs, n) -> { langs.add(rs.getString(1).toLowerCase(Locale.ROOT)); return null; }, questionId);
        return new ArrayList<>(langs);
    }

    private List<Map<String, Object>> mediaForQuestion(UUID version) {
        return db.query(
                "select ma.id,a.attachment_role,a.display_order,ma.caption,ma.alt_text,ma.mime_type,ma.byte_size," +
                        "ma.checksum_sha256,coalesce(qv.metadata->'mediaPlacements'->>ma.id::text,'') placement " +
                        "from question_media_attachment a join media_asset ma on ma.id=a.media_asset_id " +
                        "join question_version qv on qv.id=a.question_version_id " +
                        "where a.question_version_id=? and ma.lifecycle_state='READY' order by a.display_order",
                (rs, n) -> mediaMap(rs), version);
    }

    private Map<String, Object> solution(UUID questionId, String resolvedLang, String preferredLang) {
        String lang = normalizeLang(resolvedLang);
        UUID version = db.query("""
            select coalesce(
              (select sls.published_version_id from solution_language_state sls
               join solution s on s.id=sls.solution_id
               where s.question_id=? and sls.language_code=? and sls.published_version_id is not null),
              (select sv.id from solution s join solution_version sv on sv.id=s.published_version_id
               where s.question_id=? and s.status='PUBLISHED'
               order by case when sv.language_code=? then 0 when sv.language_code='en' then 1
                             when sv.language_code='bn' then 2 else 3 end
               limit 1)
            )
            """, rs -> rs.next() ? rs.getObject(1, UUID.class) : null, questionId, lang, questionId, lang);

        if (version == null) {
            version = db.query("""
                select coalesce(
                  (select sls.published_version_id from solution_language_state sls
                   join solution s on s.id=sls.solution_id
                   where s.question_id=? and sls.published_version_id is not null
                   order by case when sls.language_code='en' then 0 when sls.language_code='bn' then 1 else 2 end
                   limit 1),
                  (select sv.id from solution s join solution_version sv on sv.id=s.published_version_id
                   where s.question_id=? and s.status='PUBLISHED' limit 1)
                )
                """, rs -> rs.next() ? rs.getObject(1, UUID.class) : null, questionId, questionId);
        }
        if (version == null) return null;

        Map<String, Object> out = db.query(
                "select summary,metadata,language_code,version_no from solution_version where id=?",
                rs -> {
                    if (!rs.next()) return null;
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("summary", rs.getString(1));
                    Object metadata = json(rs.getString(2));
                    m.put("metadata", metadata);
                    String finalAnswer = null;
                    if (metadata instanceof com.fasterxml.jackson.databind.JsonNode node
                            && node.hasNonNull("finalAnswer")) {
                        finalAnswer = node.get("finalAnswer").asText();
                    }
                    m.put("finalAnswer", finalAnswer);
                    m.put("languageCode", rs.getString(3));
                    m.put("versionNo", rs.getInt(4));
                    return m;
                }, version);
        if (out == null) return null;

        out.put("steps", db.query(
                "select id,step_no,title,body,metadata from solution_step where solution_version_id=? order by step_no",
                (rs, n) -> {
                    Map<String, Object> step = new LinkedHashMap<>();
                    UUID stepId = rs.getObject("id", UUID.class);
                    step.put("id", stepId);
                    step.put("stepNo", rs.getInt("step_no"));
                    step.put("title", rs.getString("title"));
                    step.put("body", rs.getString("body"));
                    step.put("metadata", json(rs.getString("metadata")));
                    step.put("media", db.query(
                            "select ma.id,a.attachment_role,a.display_order,ma.caption,ma.alt_text,ma.mime_type,ma.byte_size," +
                                    "ma.checksum_sha256,coalesce(ss.metadata->'mediaPlacements'->>ma.id::text,'') placement " +
                                    "from solution_step_media_attachment a join media_asset ma on ma.id=a.media_asset_id " +
                                    "join solution_step ss on ss.id=a.solution_step_id " +
                                    "where a.solution_step_id=? and ma.lifecycle_state='READY' order by a.display_order",
                            (mr, mn) -> mediaMap(mr), stepId));
                    return step;
                }, version));
        return out;
    }

    private String naturalSortValue(Map<String, Object> block) {
        String number = Objects.toString(block.get("numberLabel"), "").trim();
        return number.isEmpty() ? Objects.toString(block.get("title"), "") : number;
    }

    private int naturalCompare(String left, String right) {
        java.util.regex.Matcher a = java.util.regex.Pattern.compile("(\\d+|\\D+)").matcher(left.toLowerCase(Locale.ROOT));
        java.util.regex.Matcher b = java.util.regex.Pattern.compile("(\\d+|\\D+)").matcher(right.toLowerCase(Locale.ROOT));
        while (true) {
            boolean ha = a.find(), hb = b.find();
            if (!ha || !hb) return ha == hb ? left.compareToIgnoreCase(right) : (ha ? 1 : -1);
            String x = a.group(), y = b.group();
            int c;
            if (Character.isDigit(x.charAt(0)) && Character.isDigit(y.charAt(0))) {
                String nx = x.replaceFirst("^0+(?!$)", ""), ny = y.replaceFirst("^0+(?!$)", "");
                c = Integer.compare(nx.length(), ny.length());
                if (c == 0) c = nx.compareTo(ny);
            } else c = x.compareTo(y);
            if (c != 0) return c;
        }
    }

    private String normalizeLang(String language) {
        if (language == null || language.isBlank()) return "bn";
        String v = language.trim().toLowerCase(Locale.ROOT);
        if (v.equals("english") || v.equals("english_version") || v.equals("en")) return "en";
        if (v.equals("bangla") || v.equals("bengali") || v.equals("bangla_version") || v.equals("bn")) return "bn";
        return v.length() > 10 ? v.substring(0, 10) : v;
    }

    private Map<String, Object> mediaMap(java.sql.ResultSet rs) throws java.sql.SQLException {
        Map<String, Object> m = new LinkedHashMap<>();
        UUID id = rs.getObject("id", UUID.class);
        m.put("id", id);
        m.put("role", rs.getString("attachment_role"));
        m.put("displayOrder", rs.getInt("display_order"));
        m.put("caption", rs.getString("caption"));
        m.put("altText", rs.getString("alt_text"));
        m.put("mimeType", rs.getString("mime_type"));
        m.put("byteSize", rs.getLong("byte_size"));
        m.put("checksumSha256", rs.getString("checksum_sha256"));
        m.put("placement", rs.getString("placement"));
        m.put("url", "/api/v1/media/" + id);
        return m;
    }

    private Object json(String value) {
        try { return mapper.readTree(value); } catch (Exception e) { return Map.of(); }
    }
}