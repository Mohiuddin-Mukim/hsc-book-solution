package bd.hscsolution.content;

import bd.hscsolution.commerce.ContentAccessService;
import bd.hscsolution.security.AuthPrincipal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/v1/catalog/chapters")
public class StudentChapterContentController {
    private final StudentChapterContentService service;
    private final ContentAccessService access;
    private final JdbcTemplate db;

    public StudentChapterContentController(StudentChapterContentService service,
                                           ContentAccessService access,
                                           JdbcTemplate db) {
        this.service = service;
        this.access = access;
        this.db = db;
    }

    @GetMapping("/{chapterId}/content")
    public Map<String, Object> content(@PathVariable UUID chapterId,
                                       @RequestParam(required = false) String language,
                                       @AuthenticationPrincipal AuthPrincipal principal) {
        access.requireChapter(chapterId, principal);
        return service.chapter(chapterId, resolveLanguage(language, principal));
    }

    @GetMapping("/{chapterId}/practice")
    public Map<String, Object> practice(@PathVariable UUID chapterId,
                                        @RequestParam(required = false) String questionType,
                                        @RequestParam(required = false) String classification,
                                        @RequestParam(required = false) String boardCode,
                                        @RequestParam(required = false) Integer year,
                                        @RequestParam(required = false) String language,
                                        @AuthenticationPrincipal AuthPrincipal principal) {
        access.requireChapter(chapterId, principal);
        String lang = resolveLanguage(language, principal);
        List<Map<String, Object>> questions = service.practice(
                chapterId,
                blank(questionType),
                blank(classification),
                blank(boardCode) == null ? null : boardCode.trim().toUpperCase(Locale.ROOT),
                year,
                lang);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("chapterId", chapterId);
        out.put("mode", "PRACTICE_FILTER");
        out.put("requestedLanguage", lang);
        out.put("questions", questions);
        out.put("limit", 200);
        return out;
    }

    /** Explicit ?language= wins; else account preferred_version; else bn. */
    private String resolveLanguage(String language, AuthPrincipal principal) {
        if (language != null && !language.isBlank()) {
            String v = language.trim().toLowerCase(Locale.ROOT);
            if (v.equals("english") || v.equals("english_version") || v.equals("en")) return "en";
            if (v.equals("bangla") || v.equals("bengali") || v.equals("bangla_version") || v.equals("bn")) return "bn";
            return v;
        }
        if (principal != null && principal.userId() != null) {
            try {
                String preferred = db.query(
                        "select preferred_version from app_user where id=?",
                        rs -> rs.next() ? rs.getString(1) : null,
                        UUID.fromString(principal.userId()));
                if ("ENGLISH_VERSION".equalsIgnoreCase(preferred)) return "en";
                if ("BANGLA_VERSION".equalsIgnoreCase(preferred)) return "bn";
            } catch (Exception ignored) { }
        }
        return "bn";
    }

    private String blank(String x) {
        return x == null || x.isBlank() ? null : x.trim().toUpperCase(Locale.ROOT);
    }
}