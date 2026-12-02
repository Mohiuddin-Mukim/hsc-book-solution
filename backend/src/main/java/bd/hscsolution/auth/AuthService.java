package bd.hscsolution.auth;

import bd.hscsolution.security.*;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.googleapis.javanet.GoogleNetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;

import java.time.Instant;
import java.util.regex.Pattern;
import java.util.*;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AuthService {
    private final JdbcTemplate db;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final SecurityProperties p;
    private final LoginRateLimiter limiter;
    private final AuditService audit;
    private static final Pattern EMAIL_DOMAIN_PATTERN = Pattern.compile("^[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)+$");

    public AuthService(JdbcTemplate db, PasswordEncoder encoder, JwtService jwt, SecurityProperties p,
                       LoginRateLimiter limiter, AuditService audit) {
        this.db = db;
        this.encoder = encoder;
        this.jwt = jwt;
        this.p = p;
        this.limiter = limiter;
        this.audit = audit;
    }

    /**
     * Public registration. The client cannot choose a role; every public registration
     * is assigned STUDENT by the server.
     */
    @Transactional
    public AuthDtos.RegisterResponse register(AuthDtos.RegisterRequest req, String ip) {
        String email = normalizeEmail(req.email());
        String key = "register|" + email + "|" + ip;
        if (!limiter.allow(key, p.loginRateLimit(), p.loginRateWindowSeconds()))
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many registration attempts. Try again later.");

        String preferredVersion = normalizeVersion(req.preferredVersion());
        Integer exists = db.queryForObject("select count(*) from app_user where lower(email)=lower(?)", Integer.class, email);
        if (exists != null && exists > 0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");

        UUID userId = UUID.randomUUID();
        String passwordHash = encoder.encode(req.password().trim());
        try {
            db.update("insert into app_user(id,email,password_hash,display_name,preferred_version,status,email_verified) values(?,?,?,?,?,'ACTIVE',false)",
                    userId, email, passwordHash, req.displayName().trim(), preferredVersion);
            UUID studentRoleId = db.queryForObject("select id from role where code='STUDENT'", UUID.class);
            if (studentRoleId == null) throw new IllegalStateException("STUDENT role is missing. Check V8 migration.");
            db.update("insert into user_role(user_id,role_id) values(?,?)", userId, studentRoleId);
            audit.record(userId, "REGISTER", "APP_USER", userId, Map.of("clientType", "ANDROID", "role", "STUDENT", "preferredVersion", preferredVersion), null);
            limiter.clear(key);
            return new AuthDtos.RegisterResponse(userId.toString(), email, req.displayName().trim(), "ACTIVE", "STUDENT", preferredVersion);
        } catch (DuplicateKeyException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with this email already exists.");
        }
    }

    @Transactional
    public AuthDtos.LoginResponse login(AuthDtos.LoginRequest req, String ip, String clientType) {
        String email = normalizeEmail(req.email());
        String key = email + "|" + ip;
        if (!limiter.allow(key, p.loginRateLimit(), p.loginRateWindowSeconds()))
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many login attempts. Try again later.");
        var users = db.query("select id,email,password_hash,display_name,status,preferred_version from app_user where lower(email)=lower(?)",
                (rs, n) -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("id", rs.getObject("id", UUID.class));
                    m.put("email", rs.getString("email"));
                    m.put("hash", rs.getString("password_hash"));
                    m.put("name", rs.getString("display_name"));
                    m.put("status", rs.getString("status"));
                    m.put("version", rs.getString("preferred_version"));
                    return m;
                }, email);
        if (users.isEmpty() || users.get(0).get("hash") == null || !encoder.matches(req.password(), (String) users.get(0).get("hash")) || !"ACTIVE".equals(users.get(0).get("status"))) {
            audit.record(null, "LOGIN_FAILED", "APP_USER", null, Map.of("email", email), null);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        UUID userId = (UUID) users.get(0).get("id");
        return issueSession(userId, (String) users.get(0).get("email"), roles(userId), permissions(userId),
                (String) users.get(0).get("version"), clientType, "LOGIN_SUCCESS");
    }

    @Transactional
    public AuthDtos.LoginResponse googleLogin(AuthDtos.GoogleLoginRequest req, String ip, String clientType) {
        if (p.googleWebClientId() == null || p.googleWebClientId().isBlank())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is not configured on the server.");
        String email;
        String subject;
        String name;
        try {
            var verifier = new GoogleIdTokenVerifier.Builder(GoogleNetHttpTransport.newTrustedTransport(), GsonFactory.getDefaultInstance())
                    .setAudience(Collections.singletonList(p.googleWebClientId())).build();
            GoogleIdToken token = verifier.verify(req.idToken());
            if (token == null) throw new IllegalArgumentException("Invalid Google ID token");
            var payload = token.getPayload();
            email = normalizeEmail(payload.getEmail());
            subject = payload.getSubject();
            name = payload.get("name") instanceof String n ? n : email;
            if (!Boolean.TRUE.equals(payload.getEmailVerified()))
                throw new IllegalArgumentException("Google email is not verified");
        } catch (Exception e) {
            audit.record(null, "GOOGLE_LOGIN_FAILED", "APP_USER", null, Map.of(), null);
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Google sign-in could not be verified.");
        }

        var identities = db.query("select user_id from user_identity where provider='GOOGLE' and provider_subject=?",
                (rs, n) -> rs.getObject(1, UUID.class), subject);
        UUID userId;
        if (!identities.isEmpty()) {
            userId = identities.get(0);
        } else {
            var existing = db.query("select id,status from app_user where lower(email)=lower(?)",
                    (rs, n) -> new Object[]{rs.getObject(1, UUID.class), rs.getString(2)}, email);
            if (!existing.isEmpty()) {
                userId = (UUID) existing.get(0)[0];
                if (!"ACTIVE".equals(existing.get(0)[1]))
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This account is not active.");
                db.update("insert into user_identity(user_id,provider,provider_subject,email_at_link) values(?,?,?,?)", userId, "GOOGLE", subject, email);
            } else {
                userId = UUID.randomUUID();
                db.update("insert into app_user(id,email,password_hash,display_name,preferred_version,status,email_verified) values(?,?,?,?, 'BANGLA_VERSION','ACTIVE',true)", userId, email, null, name);
                UUID roleId = db.queryForObject("select id from role where code='STUDENT'", UUID.class);
                if (roleId == null) throw new IllegalStateException("STUDENT role is missing. Check V8 migration.");
                db.update("insert into user_role(user_id,role_id) values(?,?)", userId, roleId);
                db.update("insert into user_identity(user_id,provider,provider_subject,email_at_link) values(?,?,?,?)", userId, "GOOGLE", subject, email);
            }
        }
        return issueSession(userId, email, roles(userId), permissions(userId), preferredVersion(userId), clientType, "GOOGLE_LOGIN_SUCCESS");
    }

    private AuthDtos.LoginResponse issueSession(UUID userId, String email, List<String> roles, List<String> perms, String version, String clientType, String auditAction) {
        String access = jwt.createAccessToken(userId.toString(), email, roles, perms);
        String raw = UUID.randomUUID() + "." + UUID.randomUUID();
        Instant exp = Instant.now().plusSeconds(p.refreshTokenDays() * 86400L);
        db.update("insert into refresh_token(user_id,token_hash,expires_at) values(?,?,?)", userId, Hashing.sha256(raw), java.sql.Timestamp.from(exp));
        String safe = clientType != null && !clientType.isBlank() ? clientType : "UNKNOWN";
        audit.record(userId, auditAction, "APP_USER", userId, Map.of("clientType", safe), null);
        String returned = "ANDROID".equalsIgnoreCase(safe) ? raw : null;
        return new AuthDtos.LoginResponse(access, returned, jwt.expiration(access), userId.toString(), email, roles, perms, version);
    }

    @Transactional
    public AuthDtos.LoginResponse refresh(String raw) {
        if (raw == null || raw.isBlank())
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token is required");
        String h = Hashing.sha256(raw);
        var rows = db.query(
                "select rt.id,rt.user_id,rt.expires_at,rt.revoked_at,u.email,u.status from refresh_token rt join app_user u on u.id=rt.user_id where rt.token_hash=?",
                (rs, n) -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("id", rs.getObject("id", UUID.class));
                    m.put("userId", rs.getObject("user_id", UUID.class));
                    m.put("expires", rs.getTimestamp("expires_at").toInstant());
                    m.put("revoked", rs.getTimestamp("revoked_at"));
                    m.put("email", rs.getString("email"));
                    m.put("status", rs.getString("status"));
                    return m;
                }, h);
        if (rows.isEmpty())
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token");
        var r = rows.get(0);
        if (r.get("revoked") != null || Instant.now().isAfter((Instant) r.get("expires"))
                || !"ACTIVE".equals(r.get("status")))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token is expired or revoked");
        UUID uid = (UUID) r.get("userId");
        List<String> roles = roles(uid);
        List<String> permissions = permissions(uid);
        String access = jwt.createAccessToken(uid.toString(), (String) r.get("email"), roles, permissions);
        String newRaw = UUID.randomUUID() + "." + UUID.randomUUID();
        UUID newId = UUID.randomUUID();
        Instant exp = Instant.now().plusSeconds(p.refreshTokenDays() * 86400L);

        // ১. আগে নতুন refresh_token রো ইনসার্ট করুন যাতে newId ডাটাবেসে বিদ্যমান থাকে
        db.update("insert into refresh_token(id,user_id,token_hash,expires_at) values(?,?,?,?)", newId, uid,
                Hashing.sha256(newRaw), java.sql.Timestamp.from(exp));

        // ২. তারপর পুরোনো টোকেন revoke করে replaced_by-তে newId বসান
        db.update("update refresh_token set revoked_at=now(),last_used_at=now(),replaced_by=? where id=?", newId,
                (UUID) r.get("id"));

        audit.record(uid, "TOKEN_REFRESH", "APP_USER", uid, Map.of(), null);
        return new AuthDtos.LoginResponse(access, newRaw, jwt.expiration(access), uid.toString(), (String) r.get("email"),
                roles, permissions, preferredVersion(uid));
    }

    public void logout(String raw, UUID actor) {
        if (raw != null && !raw.isBlank())
            db.update("update refresh_token set revoked_at=coalesce(revoked_at,now()) where token_hash=?",
                    Hashing.sha256(raw));
        audit.record(actor, "LOGOUT", "APP_USER", actor, Map.of(), null);
    }

    public AuthDtos.MeResponse me(UUID uid) {
        var u = db.queryForMap("select email,display_name,preferred_version from app_user where id=?", uid);
        return new AuthDtos.MeResponse(uid.toString(), (String) u.get("email"), (String) u.get("display_name"), roles(uid),
                permissions(uid), (String) u.get("preferred_version"));
    }

    private String preferredVersion(UUID uid) {
        return db.queryForObject("select preferred_version from app_user where id=?", String.class, uid);
    }

    public static String normalizeVersion(String value) {
        if (value == null || value.isBlank()) return "BANGLA_VERSION";
        String v = value.trim().toUpperCase(Locale.ROOT);
        if (v.equals("BN") || v.equals("BANGLA") || v.equals("BANGLA_VERSION")) return "BANGLA_VERSION";
        if (v.equals("EN") || v.equals("ENGLISH") || v.equals("ENGLISH_VERSION")) return "ENGLISH_VERSION";
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Preferred version must be BANGLA_VERSION or ENGLISH_VERSION");
    }

    private static String normalizeEmail(String raw) {
        if (raw == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email is required");
        String email = raw.trim().toLowerCase(Locale.ROOT);
        if (email.length() > 320 || email.contains("..") || !email.matches("^[^\\s@]+@[^\\s@]+$"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid email address.");
        String domain = email.substring(email.lastIndexOf('@') + 1);
        if (!EMAIL_DOMAIN_PATTERN.matcher(domain).matches() || domain.startsWith("xn--") && domain.length() < 6)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enter a valid email address.");
        return email;
    }

    private List<String> roles(UUID uid) {
        return db.query("select r.code from role r join user_role ur on ur.role_id=r.id where ur.user_id=? order by r.code",
                (rs, n) -> rs.getString(1), uid);
    }

    private List<String> permissions(UUID uid) {
        return db.query(
                "select distinct p.code from permission p join role_permission rp on rp.permission_id=p.id join user_role ur on ur.role_id=rp.role_id where ur.user_id=? order by p.code",
                (rs, n) -> rs.getString(1), uid);
    }
}
