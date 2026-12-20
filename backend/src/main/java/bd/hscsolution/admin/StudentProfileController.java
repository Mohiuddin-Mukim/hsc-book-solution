package bd.hscsolution.admin;

import bd.hscsolution.auth.PasswordPolicy;
import bd.hscsolution.media.MediaProperties;
import bd.hscsolution.media.MediaStorageRouter;
import bd.hscsolution.security.*;
import jakarta.validation.Valid;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

@RestController
@RequestMapping("/api/v1/student/profile")
@PreAuthorize("hasRole('STUDENT')")
public class StudentProfileController {
    private final JdbcTemplate db;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final MediaStorageRouter storage;
    private final MediaProperties media;

    public StudentProfileController(JdbcTemplate d, PasswordEncoder e, AuditService a, MediaStorageRouter s, MediaProperties m) {
        db = d;
        encoder = e;
        audit = a;
        storage = s;
        media = m;
    }

    private UUID uid(AuthPrincipal p) {
        return UUID.fromString(p.userId());
    }

    @GetMapping
    public StudentProfileDtos.ProfileResponse get(@AuthenticationPrincipal AuthPrincipal p) {
        UUID id = uid(p);
        var u = db.queryForMap(
                "select id,email,display_name,phone,bio,avatar_url,status,email_verified,preferred_version,created_at from app_user where id=?",
                id
        );
        var plan = db.query(
                "select p.name,s.status,s.ends_at from subscription s join plan p on p.id=s.plan_id where s.user_id=? order by case when s.status='ACTIVE' and s.ends_at>now() then 0 else 1 end, s.ends_at desc limit 1",
                rs -> {
                    if (!rs.next()) return null;
                    return new String[]{rs.getString(1), rs.getString(2), rs.getObject(3).toString()};
                },
                id
        );
        List<StudentProfileDtos.BookmarkItem> bm = db.query("""
                select b.id,b.question_id,coalesce(qv.stem,'Question'),coalesce(s.name,''),coalesce(c.title,''),
                       q.question_type,q.difficulty,b.note,
                       coalesce(nullif(btrim(q.source_label), ''),
                                (select string_agg(distinct coalesce(nullif(btrim(eb.name), ''), eb.code), ', ')
                                 from question_board_year qby
                                 join exam_board eb on eb.id=qby.board_id
                                 where qby.question_id=q.id)),
                       coalesce(q.source_year,
                                (select max(qby.exam_year) from question_board_year qby where qby.question_id=q.id)),
                       b.created_at,b.updated_at
                from bookmark b
                join question q on q.id=b.question_id
                left join question_version qv on qv.id=q.published_version_id
                left join chapter c on c.id=q.chapter_id
                left join paper pa on pa.id=c.paper_id
                left join subject s on s.id=pa.subject_id
                where b.user_id=?
                order by b.updated_at desc limit 5
                """,
                (rs, i) -> new StudentProfileDtos.BookmarkItem(
                        rs.getObject(1, UUID.class).toString(),
                        rs.getObject(2, UUID.class).toString(),
                        rs.getString(3),
                        rs.getString(4),
                        rs.getString(5),
                        rs.getString(6),
                        rs.getString(7),
                        rs.getString(8),
                        rs.getString(9),
                        rs.getObject(10) == null ? null : ((Number) rs.getObject(10)).shortValue(),
                        rs.getObject(11).toString(),
                        rs.getObject(12).toString()
                ),
                id
        );
        List<StudentProfileDtos.TransactionItem> tx = db.query(
                "select co.id,coalesce(m.reference_code,co.order_code),p.name,co.amount_minor,co.currency,case when m.status='APPROVED' and not exists(select 1 from subscription s0 where s0.order_id=co.id and s0.status='ACTIVE' and s0.ends_at>now()) then 'EXPIRED' when m.status is not null then m.status else co.status end,coalesce(m.payment_method,pay.provider),coalesce(m.transaction_id,pay.provider_payment_id),co.created_at,m.reviewed_at,m.rejection_reason,case when exists(select 1 from entitlement e join subscription s on s.id=e.subscription_id where s.order_id=co.id and s.status='ACTIVE' and s.ends_at>now()) then 'ACTIVE' else 'NONE' end,(select max(s2.ends_at) from subscription s2 where s2.order_id=co.id),case when m.id is null then 'GATEWAY' else 'MANUAL' end from customer_order co join plan p on p.id=co.plan_id left join payment pay on pay.order_id=co.id left join manual_payment_request m on m.order_id=co.id where co.user_id=? order by co.created_at desc limit 100",
                (rs, i) -> new StudentProfileDtos.TransactionItem(
                        rs.getObject(1, UUID.class).toString(),
                        rs.getString(2),
                        rs.getString(3),
                        rs.getLong(4),
                        rs.getString(5),
                        rs.getString(6),
                        rs.getString(7),
                        rs.getString(8),
                        rs.getObject(9) == null ? null : rs.getObject(9).toString(),
                        rs.getObject(10) == null ? null : rs.getObject(10).toString(),
                        rs.getString(11),
                        rs.getString(12),
                        rs.getObject(13) == null ? null : rs.getObject(13).toString(),
                        rs.getString(14)
                ),
                id
        );
        int devices = db.queryForObject(
                "select count(*) from device where user_id=? and status='ACTIVE'",
                Integer.class,
                id
        );
        String last = db.query(
                "select last_seen_at from device where user_id=? order by last_seen_at desc nulls last limit 1",
                rs -> {
                    if (!rs.next() || rs.getObject(1) == null) return null;
                    return rs.getObject(1).toString();
                },
                id
        );
        var sec = new StudentProfileDtos.SecurityInfo(Boolean.TRUE.equals(u.get("email_verified")), devices, last);
        return new StudentProfileDtos.ProfileResponse(
                id.toString(),
                (String) u.get("email"),
                (String) u.get("display_name"),
                (String) u.get("phone"),
                (String) u.get("bio"),
                (String) u.get("avatar_url"),
                (String) u.get("status"),
                (String) u.get("preferred_version"),
                u.get("created_at").toString(),
                plan == null ? null : plan[0],
                plan == null ? null : plan[1],
                plan == null ? null : plan[2],
                bm,
                tx,
                sec
        );
    }

    @PatchMapping
    public StudentProfileDtos.ProfileResponse update(
            @Valid @RequestBody StudentProfileDtos.UpdateRequest r,
            @AuthenticationPrincipal AuthPrincipal p
    ) {
        if (r.displayName() == null || r.displayName().isBlank()) {
            throw new IllegalArgumentException("Display name is required");
        }
        String version = "ENGLISH_VERSION".equals(r.preferredVersion()) ? "ENGLISH_VERSION" : "BANGLA_VERSION";
        String cleanName = r.displayName().trim();
        String cleanPhone = blank(r.phone());
        String cleanBio = blank(r.bio());

        db.update(
                "update app_user set display_name=?,phone=?,bio=?,preferred_version=?,updated_at=now() where id=?",
                cleanName, cleanPhone, cleanBio, version, uid(p)
        );

        Map<String, Object> details = new LinkedHashMap<>();
        details.put("displayName", cleanName);
        details.put("phone", cleanPhone);
        details.put("bio", cleanBio);
        details.put("preferredVersion", version);

        audit.record(uid(p), "PROFILE_UPDATE", "APP_USER", uid(p), null, details);
        return get(p);
    }

    @PostMapping("/password")
    public ResponseEntity<Void> password(
            @Valid @RequestBody StudentProfileDtos.PasswordChangeRequest r,
            @AuthenticationPrincipal AuthPrincipal p
    ) {
        if (!PasswordPolicy.valid(r.newPassword())) {
            throw new IllegalArgumentException("Password must be 8+ characters and include upper-case, lower-case and a digit");
        }
        String hash = db.queryForObject("select password_hash from app_user where id=?", String.class, uid(p));
        if (hash == null || !encoder.matches(r.currentPassword(), hash)) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED, "Current password is incorrect");
        }
        db.update("update app_user set password_hash=?,updated_at=now() where id=?", encoder.encode(r.newPassword()), uid(p));
        db.update("update refresh_token set revoked_at=coalesce(revoked_at,now()) where user_id=?", uid(p));
        audit.record(uid(p), "PASSWORD_CHANGE", "APP_USER", uid(p), null, Map.of("changed", true));
        return ResponseEntity.noContent().build();
    }

    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public StudentProfileDtos.ProfileResponse avatar(
            @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal AuthPrincipal p
    ) {
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Image is required");
        if (file.getSize() > 5_000_000) throw new IllegalArgumentException("Profile image must be 5 MB or smaller");
        String type = file.getContentType();
        if (type == null || !media.allowedMimeTypes().contains(type.toLowerCase())) {
            throw new IllegalArgumentException("Unsupported profile image type");
        }
        String ext = switch (type.toLowerCase()) {
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> "jpg";
        };
        UUID id = uid(p);
        String key = "profiles/" + id + "/avatar-" + UUID.randomUUID() + "." + ext;
        try {
            Path tmp = Files.createTempFile("profile-avatar-", "." + ext);
            file.transferTo(tmp);
            String old = db.query(
                    "select storage_key from profile_avatar where user_id=?",
                    rs -> rs.next() ? rs.getString(1) : null,
                    id
            );
            storage.put(key, tmp, type);
            db.update(
                    "insert into profile_avatar(user_id,storage_key,mime_type,byte_size,updated_at) values(?,?,?,?,now()) on conflict(user_id) do update set storage_key=excluded.storage_key,mime_type=excluded.mime_type,byte_size=excluded.byte_size,updated_at=now()",
                    id, key, type, file.getSize()
            );
            db.update("update app_user set avatar_url=? where id=?", "/api/v1/student/profile/avatar", id);
            if (old != null) {
                try {
                    storage.delete(old);
                } catch (Exception ignored) {
                }
            }
            Files.deleteIfExists(tmp);
            audit.record(id, "PROFILE_AVATAR_UPDATE", "APP_USER", id, null, Map.of("avatar", true));
            return get(p);
        } catch (Exception e) {
            throw new IllegalArgumentException("Could not save profile image", e);
        }
    }

    @GetMapping("/avatar")
    public ResponseEntity<InputStreamResource> avatar(@AuthenticationPrincipal AuthPrincipal p) {
        var x = db.query(
                "select storage_key,mime_type from profile_avatar where user_id=?",
                rs -> rs.next() ? new String[]{rs.getString(1), rs.getString(2)} : null,
                uid(p)
        );
        if (x == null) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND, "Profile image not found");
        }
        try {
            return ResponseEntity.ok()
                    .cacheControl(CacheControl.noCache())
                    .contentType(MediaType.parseMediaType(x[1]))
                    .body(new InputStreamResource(storage.open(x[0])));
        } catch (Exception e) {
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND, "Profile image not found");
        }
    }

    @PatchMapping("/bookmarks/{bookmarkId}/note")
    public StudentProfileDtos.BookmarkItem note(
            @PathVariable UUID bookmarkId,
            @Valid @RequestBody StudentProfileDtos.BookmarkNoteRequest r,
            @AuthenticationPrincipal AuthPrincipal p
    ) {
        db.update(
                "update bookmark set note=?,updated_at=now() where id=? and user_id=?",
                blank(r.note()), bookmarkId, uid(p)
        );
        return db.queryForObject("""
                select b.id,b.question_id,coalesce(qv.stem,'Question'),coalesce(s.name,''),coalesce(c.title,''),
                       q.question_type,q.difficulty,b.note,
                       coalesce(nullif(btrim(q.source_label), ''),
                                (select string_agg(distinct coalesce(nullif(btrim(eb.name), ''), eb.code), ', ')
                                 from question_board_year qby
                                 join exam_board eb on eb.id=qby.board_id
                                 where qby.question_id=q.id)),
                       coalesce(q.source_year,
                                (select max(qby.exam_year) from question_board_year qby where qby.question_id=q.id)),
                       b.created_at,b.updated_at
                from bookmark b
                join question q on q.id=b.question_id
                left join question_version qv on qv.id=q.published_version_id
                left join chapter c on c.id=q.chapter_id
                left join paper pa on pa.id=c.paper_id
                left join subject s on s.id=pa.subject_id
                where b.id=? and b.user_id=?
                """,
                (rs, i) -> new StudentProfileDtos.BookmarkItem(
                        rs.getObject(1, UUID.class).toString(),
                        rs.getObject(2, UUID.class).toString(),
                        rs.getString(3),
                        rs.getString(4),
                        rs.getString(5),
                        rs.getString(6),
                        rs.getString(7),
                        rs.getString(8),
                        rs.getString(9),
                        rs.getObject(10) == null ? null : ((Number) rs.getObject(10)).shortValue(),
                        rs.getObject(11).toString(),
                        rs.getObject(12).toString()
                ),
                bookmarkId, uid(p)
        );
    }

    private static String blank(String x) {
        return x == null || x.isBlank() ? null : x.trim();
    }
}