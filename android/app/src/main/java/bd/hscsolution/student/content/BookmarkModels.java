package bd.hscsolution.student.content;

import java.time.Instant;

public final class BookmarkModels {
    private BookmarkModels() {}
    public record BookmarkResponse(String questionId, boolean bookmarked, String createdAt) {}
    public record BookmarkItem(String bookmarkId,String questionId,String title,String subject,String chapter,String questionType,String difficulty,String note,String sourceLabel,Short sourceYear,String createdAt,String updatedAt) {}
}
