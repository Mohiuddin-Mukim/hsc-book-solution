package bd.hscsolution.student;

import bd.hscsolution.catalog.entity.AcademicEnums.ContentStatus;
import bd.hscsolution.catalog.repository.QuestionRepository;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

@Service
public class BookmarkService {
    private final BookmarkRepository bookmarks;
    private final QuestionRepository questions;
    private final JdbcTemplate db;

    public BookmarkService(BookmarkRepository bookmarks, QuestionRepository questions, JdbcTemplate db) {
        this.bookmarks = bookmarks;
        this.questions = questions;
        this.db = db;
    }

    public BookmarkDtos.BookmarkResponse get(UUID userId, UUID questionId) {
        if (!questions.existsById(questionId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found");
        }
        boolean marked = bookmarks.exists(userId, questionId);
        return new BookmarkDtos.BookmarkResponse(
                questionId,
                marked,
                marked ? bookmarks.createdAt(userId, questionId) : null
        );
    }

    public BookmarkDtos.BookmarkResponse add(UUID userId, UUID questionId) {
        return add(userId, questionId, null);
    }

    public BookmarkDtos.BookmarkResponse add(UUID userId, UUID questionId, String note) {
        ensurePublished(questionId);
        bookmarks.add(userId, questionId);
        db.update("update bookmark set note=?,updated_at=now() where user_id=? and question_id=?",
                note == null || note.isBlank() ? null : note.trim(), userId, questionId);
        return get(userId, questionId);
    }

    public BookmarkDtos.BookmarkResponse remove(UUID userId, UUID questionId) {
        if (!questions.existsById(questionId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found");
        }
        bookmarks.remove(userId, questionId);
        return get(userId, questionId);
    }

    public List<BookmarkDtos.BookmarkItem> listDetailed(UUID userId, String q, String tag, String type) {
        String term = (q == null || q.isBlank()) ? null : q.trim();
        String normalizedType = (type == null || type.isBlank() || "All".equalsIgnoreCase(type.trim()))
                ? null
                : type.trim();
        String normalizedTag = (tag == null || tag.isBlank()) ? null : tag.trim();
        String tagPattern = (normalizedTag == null) ? null : "%" + normalizedTag + "%";

        String sql = """
                select
                    b.id,
                    b.question_id,
                    coalesce(qv.stem, 'Question'),
                    coalesce(s.name, ''),
                    coalesce(c.title, ''),
                    q.question_type,
                    q.difficulty,
                    b.note,
                    coalesce(q.source_label, (select string_agg(distinct eb.name, ', ' order by eb.name) from question_board_year qby join exam_board eb on eb.id=qby.board_id where qby.question_id=q.id)),
                    coalesce(q.source_year, (select max(qby.exam_year)::smallint from question_board_year qby where qby.question_id=q.id)),
                    b.created_at,
                    b.updated_at
                from bookmark b
                join question q on q.id = b.question_id
                left join question_version qv on qv.id = coalesce(
                    (select qls.published_version_id from question_language_state qls
                     where qls.question_id=q.id and qls.language_code='bn' and qls.published_version_id is not null),
                    q.published_version_id,
                    (select qls.published_version_id from question_language_state qls
                     where qls.question_id=q.id and qls.published_version_id is not null
                     order by case when qls.language_code='en' then 0 else 1 end, qls.language_code limit 1)
                )
                left join chapter c on c.id = q.chapter_id
                left join paper pa on pa.id = c.paper_id
                left join subject s on s.id = pa.subject_id
                where b.user_id = ?
                  and (?::text is null or qv.stem ilike '%' || ?::text || '%')
                  and (?::text is null or q.question_type = ?::text)
                  and (
                    ?::text is null
                    or exists (
                      select 1
                      from question_tag qt
                      join tag t on t.id = qt.tag_id
                      where qt.question_version_id = q.published_version_id
                        and (t.code = ?::text or t.label ilike ?::text)
                    )
                  )
                order by b.updated_at desc
                """;

        return db.query(
                sql,
                (rs, i) -> {
                    Number sourceYear = (Number) rs.getObject(10);
                    return new BookmarkDtos.BookmarkItem(
                            rs.getObject(1, UUID.class),
                            rs.getObject(2, UUID.class),
                            rs.getString(3),
                            rs.getString(4),
                            rs.getString(5),
                            rs.getString(6),
                            rs.getString(7),
                            rs.getString(8),
                            rs.getString(9),
                            sourceYear != null ? sourceYear.shortValue() : null,
                            rs.getObject(11, Timestamp.class).toInstant(),
                            rs.getObject(12, Timestamp.class).toInstant()
                    );
                },
                userId,
                term, term,
                normalizedType, normalizedType,
                normalizedTag, normalizedTag, tagPattern
        );


    }

    public BookmarkDtos.BookmarkItem updateNote(UUID userId, UUID bookmarkId, String note) {
        int n = db.update(
                "update bookmark set note = ?, updated_at = now() where id = ? and user_id = ?",
                note == null || note.isBlank() ? null : note.trim(),
                bookmarkId,
                userId
        );
        if (n == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Bookmark not found");
        }
        return listDetailed(userId, null, null, null).stream()
                .filter(x -> x.bookmarkId().equals(bookmarkId))
                .findFirst()
                .orElseThrow();
    }

    public List<BookmarkDtos.BookmarkResponse> list(UUID userId) {
        return bookmarks.list(userId);
    }

    private void ensurePublished(UUID questionId) {
        var q = questions.findById(questionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Question not found"));
        if (q.status != ContentStatus.PUBLISHED || q.publishedVersionId == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Published question not found");
        }
    }
}