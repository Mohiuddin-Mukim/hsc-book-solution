package bd.hscsolution.student;

import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.UUID;

public final class BookmarkDtos {
    private BookmarkDtos() {}
    public record BookmarkResponse(UUID questionId, boolean bookmarked, Instant createdAt) {}
    public record NoteRequest(String note) {}
    public record BookmarkItem(UUID bookmarkId, UUID questionId, String title, String subject, String chapter, String questionType, String difficulty, String note, Instant createdAt, Instant updatedAt) {}
}
