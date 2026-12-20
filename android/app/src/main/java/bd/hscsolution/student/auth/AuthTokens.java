package bd.hscsolution.student.auth;

public record AuthTokens(String accessToken, String refreshToken, long expiresAtEpochMs, String userId) {
    public AuthTokens(String accessToken, String refreshToken, long expiresAtEpochMs) {
        this(accessToken, refreshToken, expiresAtEpochMs, null);
    }
}
