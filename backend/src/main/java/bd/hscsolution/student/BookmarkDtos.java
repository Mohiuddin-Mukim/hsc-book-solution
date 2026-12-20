package bd.hscsolution.student;

import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class BookmarkDtos {
    private BookmarkDtos() {}
    public record BookmarkResponse(UUID questionId, boolean bookmarked, Instant createdAt) {}
    public record NoteRequest(@Size(max = 1000) String note) {}
    public record BookmarkItem(UUID bookmarkId, UUID questionId, String title, String subject, String chapter, String questionType, String difficulty, String note, String sourceLabel, Short sourceYear, Instant createdAt, Instant updatedAt) {}
}
