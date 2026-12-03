package bd.hscsolution.auth;

import bd.hscsolution.security.AuditService;
import bd.hscsolution.security.Hashing;
import bd.hscsolution.security.SecurityProperties;
import jakarta.transaction.Transactional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;

@Service
public class PasswordResetService {
    private static final int OTP_LENGTH = 6;
    private static final int MAX_ATTEMPTS = 5;
    private static final int OTP_TTL_MINUTES = 10;
    private static final int RESEND_COOLDOWN_SECONDS = 60;
    private static final int MAX_SENDS_PER_WINDOW = 3;
    private static final int SEND_WINDOW_MINUTES = 15;
    private static final int RESET_TOKEN_TTL_MINUTES = 10;

    private final JdbcTemplate db;
    private final JavaMailSender mail;
    private final PasswordEncoder encoder;
    private final SecurityProperties security;
    private final AuditService audit;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetService(JdbcTemplate db, JavaMailSender mail, PasswordEncoder encoder,
                                SecurityProperties security, AuditService audit) {
        this.db = db;
        this.mail = mail;
        this.encoder = encoder;
        this.security = security;
        this.audit = audit;
    }

    @Transactional
    public PasswordResetDtos.RequestOtpResponse requestOtp(String rawEmail, String ip) {
        String email = EmailValidation.normalizeAndValidate(rawEmail);
        Integer ipCount = db.queryForObject(
                "select count(*) from password_reset_otp where created_at >= now() - (? * interval '1 minute') and request_ip=?",
                Integer.class, SEND_WINDOW_MINUTES, ip);
        if (ipCount != null && ipCount >= 10) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many password reset requests. Please try again later.");
        }

        var users = db.query("select id,email,status from app_user where lower(email)=lower(?)",
                (rs, i) -> new Object[]{rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3)}, email);
        // Do not reveal whether the account exists.
        if (users.isEmpty() || !"ACTIVE".equals(users.get(0)[2])) {
            audit.record(null, "PASSWORD_RESET_REQUEST", "APP_USER", null,
                    java.util.Map.of("email", email), null);
            return new PasswordResetDtos.RequestOtpResponse(
                    null, "If an active account exists for this email, a verification code has been sent.", 0);
        }

        UUID userId = (UUID) users.get(0)[0];
        Integer recent = db.queryForObject(
                "select count(*) from password_reset_otp where user_id=? and created_at >= now() - (? * interval '1 minute')",
                Integer.class, userId, SEND_WINDOW_MINUTES);
        if (recent != null && recent >= MAX_SENDS_PER_WINDOW) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Too many reset codes requested. Please try again later.");
        }

        var latest = db.query(
                "select id,resend_available_at from password_reset_otp where user_id=? order by created_at desc limit 1",
                (rs, i) -> new Object[]{rs.getObject(1, UUID.class), rs.getObject(2, OffsetDateTime.class)}, userId);
        if (!latest.isEmpty() && latest.get(0)[1] != null && ((OffsetDateTime) latest.get(0)[1]).isAfter(OffsetDateTime.now())) {
            long seconds = Math.max(1, java.time.Duration.between(OffsetDateTime.now(), (OffsetDateTime) latest.get(0)[1]).getSeconds());
            return new PasswordResetDtos.RequestOtpResponse(
                    ((UUID) latest.get(0)[0]).toString(), "A verification code was already sent. Please wait before requesting another.", seconds);
        }

        db.update("update password_reset_otp set used_at=coalesce(used_at, now()) where user_id=? and used_at is null",
                userId);

        String otp = String.format(Locale.ROOT, "%0" + OTP_LENGTH + "d", random.nextInt(1_000_000));
        UUID otpId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime expires = now.plusMinutes(OTP_TTL_MINUTES);
        OffsetDateTime resendAt = now.plusSeconds(RESEND_COOLDOWN_SECONDS);
        try {
            db.update("insert into password_reset_otp(id,user_id,email,otp_hash,expires_at,resend_available_at,max_attempts,request_ip) values(?,?,?,?,?,?,?,?)",
                    otpId, userId, email, hashSecret(otp), expires, resendAt, MAX_ATTEMPTS, ip);
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "A reset code is already being processed. Please wait and try again.");
        }

        sendOtpEmail(email, otp);
        audit.record(userId, "PASSWORD_RESET_OTP_SENT", "APP_USER", userId,
                java.util.Map.of("expiresAt", expires.toString()), null);
        return new PasswordResetDtos.RequestOtpResponse(
                otpId.toString(), "If an active account exists for this email, a verification code has been sent.", RESEND_COOLDOWN_SECONDS);
    }

    @Transactional
    public PasswordResetDtos.VerifyOtpResponse verifyOtp(String challengeId, String otp) {
        UUID challenge = parseChallengeId(challengeId);
        var rows = db.query(
                "select id,user_id,otp_hash,expires_at,attempts,max_attempts from password_reset_otp " +
                        "where id=? and used_at is null order by created_at desc limit 1 for update",
                (rs, i) -> new OtpRow(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class),
                        rs.getString(3), rs.getObject(4, OffsetDateTime.class), rs.getInt(5), rs.getInt(6)), challenge);
        if (rows.isEmpty()) throw invalidOtp();
        OtpRow row = rows.get(0);
        if (row.expiresAt().isBefore(OffsetDateTime.now())) {
            db.update("update password_reset_otp set used_at=coalesce(used_at,now()) where id=?", row.id());
            throw invalidOtp();
        }
        if (row.attempts() >= row.maxAttempts()) throw lockedOtp();

        if (!MessageDigest.isEqual(hashSecret(otp).getBytes(StandardCharsets.UTF_8),
                row.otpHash().getBytes(StandardCharsets.UTF_8))) {
            int next = row.attempts() + 1;
            db.update("update password_reset_otp set attempts=? where id=?", next, row.id());
            if (next >= row.maxAttempts()) throw lockedOtp();
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Invalid verification code. Attempts remaining: " + (row.maxAttempts() - next));
        }

        String resetToken = randomToken();
        OffsetDateTime resetExpires = OffsetDateTime.now().plusMinutes(RESET_TOKEN_TTL_MINUTES);
        db.update("update password_reset_otp set verified_at=now(),reset_token_hash=?,reset_token_expires_at=? where id=?",
                hashSecret(resetToken), resetExpires, row.id());
        audit.record(row.userId(), "PASSWORD_RESET_OTP_VERIFIED", "APP_USER", row.userId(), null, null);
        return new PasswordResetDtos.VerifyOtpResponse(resetToken, RESET_TOKEN_TTL_MINUTES * 60L);
    }

    @Transactional
    public PasswordResetDtos.ResetPasswordResponse resetPassword(PasswordResetDtos.ResetPasswordRequest req) {
        String token = req.resetToken().trim();
        if (token.isBlank()) throw invalidResetToken();
        if (!PasswordPolicy.valid(req.newPassword()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Password must be 8-200 characters and contain upper/lowercase letters and a number.");

        var rows = db.query(
                "select id,user_id from password_reset_otp where reset_token_hash=? and verified_at is not null " +
                        "and reset_token_expires_at>now() and reset_used_at is null order by verified_at desc limit 1 for update",
                (rs, i) -> new Object[]{rs.getObject(1, UUID.class), rs.getObject(2, UUID.class)}, hashSecret(token));
        if (rows.isEmpty()) throw invalidResetToken();
        UUID otpId = (UUID) rows.get(0)[0];
        UUID userId = (UUID) rows.get(0)[1];
        String hash = encoder.encode(req.newPassword());
        int updated = db.update("update app_user set password_hash=?,email_verified=true,updated_at=now() where id=? and status='ACTIVE'", hash, userId);
        if (updated != 1) throw invalidResetToken();
        db.update("update refresh_token set revoked_at=coalesce(revoked_at,now()) where user_id=?", userId);
        db.update("update password_reset_otp set reset_used_at=now(),used_at=coalesce(used_at,now()) where id=?", otpId);
        audit.record(userId, "PASSWORD_RESET_COMPLETED", "APP_USER", userId, null, null);
        return new PasswordResetDtos.ResetPasswordResponse("Password reset successfully. Please sign in with your new password.");
    }

    private void sendOtpEmail(String email, String otp) {
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setTo(email);
            message.setSubject("HSC Academic Solution — Password reset code");
            message.setText("Your HSC Academic Solution verification code is: " + otp +
                    "\n\nThis code expires in " + OTP_TTL_MINUTES + " minutes.\n" +
                    "If you did not request a password reset, you can safely ignore this email.");
            mail.send(message);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "We could not send the verification email. Please try again later.");
        }
    }

    private UUID parseChallengeId(String raw) {
        try { return UUID.fromString(raw == null ? "" : raw.trim()); }
        catch (Exception e) { throw invalidOtp(); }
    }

    private String randomToken() {
        byte[] b = new byte[32]; random.nextBytes(b); return HexFormat.of().formatHex(b);
    }

    private String hashSecret(String value) {
        return Hashing.sha256(value + ":" + security.jwtSecret());
    }

    private static ResponseStatusException invalidOtp() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "The verification code is invalid or expired.");
    }
    private static ResponseStatusException lockedOtp() {
        return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many incorrect verification attempts. Request a new code.");
    }
    private static ResponseStatusException invalidResetToken() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "The password reset session is invalid or expired. Start again.");
    }

    private record OtpRow(UUID id, UUID userId, String otpHash, OffsetDateTime expiresAt, int attempts, int maxAttempts) {}
}