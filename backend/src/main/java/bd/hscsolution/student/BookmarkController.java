package bd.hscsolution.student;

import bd.hscsolution.security.AuthPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import org.springframework.web.bind.annotation.RequestParam;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/student/bookmarks")
@PreAuthorize("hasRole('STUDENT')")
public class BookmarkController {
    private final BookmarkService service;
    public BookmarkController(BookmarkService service) { this.service = service; }

    @GetMapping
    public List<BookmarkDtos.BookmarkResponse> list(@org.springframework.security.core.annotation.AuthenticationPrincipal AuthPrincipal p) {
        return service.list(UUID.fromString(p.userId()));
    }


    @GetMapping("/detailed")
    public List<BookmarkDtos.BookmarkItem> detailed(@AuthenticationPrincipal AuthPrincipal p, @RequestParam(required=false) String q, @RequestParam(required=false) String tag, @RequestParam(required=false) String type) { return service.listDetailed(UUID.fromString(p.userId()), q, tag, type); }

    @PatchMapping("/{bookmarkId}/note")
    public BookmarkDtos.BookmarkItem note(@PathVariable UUID bookmarkId, @RequestBody BookmarkDtos.NoteRequest request, @AuthenticationPrincipal AuthPrincipal p) { return service.updateNote(UUID.fromString(p.userId()), bookmarkId, request.note()); }

    @GetMapping("/{questionId}")
    public BookmarkDtos.BookmarkResponse get(@PathVariable UUID questionId,
                                              @org.springframework.security.core.annotation.AuthenticationPrincipal AuthPrincipal p) {
        return service.get(UUID.fromString(p.userId()), questionId);
    }

    @PutMapping("/{questionId}")
    public BookmarkDtos.BookmarkResponse add(@PathVariable UUID questionId,
                                              @Valid @RequestBody(required = false) BookmarkDtos.NoteRequest request,
                                              @org.springframework.security.core.annotation.AuthenticationPrincipal AuthPrincipal p) {
        return service.add(UUID.fromString(p.userId()), questionId, request == null ? null : request.note());
    }

    @DeleteMapping("/{questionId}")
    public BookmarkDtos.BookmarkResponse remove(@PathVariable UUID questionId,
                                                  @org.springframework.security.core.annotation.AuthenticationPrincipal AuthPrincipal p) {
        return service.remove(UUID.fromString(p.userId()), questionId);
    }
}
