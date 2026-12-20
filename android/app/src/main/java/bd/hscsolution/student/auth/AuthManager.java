package bd.hscsolution.student.auth;

import android.content.Context;
import bd.hscsolution.student.network.ApiErrorMapper;
import bd.hscsolution.student.network.AuthApi;
import retrofit2.Response;

public final class AuthManager {
    private final SecureTokenStore store;

    public AuthManager(Context context) {
        store = new SecureTokenStore(context);
    }

    public AuthTokens saveResponse(AuthApi.AuthResponse response) throws Exception {
        if (response.accessToken() == null || response.refreshToken() == null) {
            throw new IllegalStateException("Authentication response is incomplete.");
        }
        AuthTokens tokens = new AuthTokens(response.accessToken(), response.refreshToken(), response.expiresAt(), response.userId());
        store.save(tokens);
        return tokens;
    }

    public AuthTokens load() throws Exception {
        return store.load();
    }

    public AuthTokens current() throws Exception {
        return load();
    }

    /** Returns the authenticated user ID, including for tokens stored before userId was persisted. */
    public String currentUserId() {
        try {
            AuthTokens tokens = store.load();
            if (tokens == null) return null;
            if (tokens.userId() != null && !tokens.userId().isBlank()) return tokens.userId();
            String[] parts = tokens.accessToken() == null ? new String[0] : tokens.accessToken().split("\\.");
            if (parts.length < 2) return null;
            byte[] decoded = android.util.Base64.decode(parts[1], android.util.Base64.URL_SAFE
                    | android.util.Base64.NO_WRAP | android.util.Base64.NO_PADDING);
            String userId = new org.json.JSONObject(new String(decoded, java.nio.charset.StandardCharsets.UTF_8))
                    .optString("sub", null);
            if (userId != null && !userId.isBlank()) {
                store.save(new AuthTokens(tokens.accessToken(), tokens.refreshToken(), tokens.expiresAtEpochMs(), userId));
                return userId;
            }
        } catch (Exception ignored) { }
        return null;
    }

    public void clear() {
        store.clear();
    }

    public boolean hasSession() {
        try {
            AuthTokens t = store.load();
            return t != null && t.accessToken() != null && !t.accessToken().isBlank();
        } catch (Exception e) {
            return false;
        }
    }

    public boolean hasRefreshToken() {
        try {
            AuthTokens t=store.load();
            return t != null && t.refreshToken()!=null && !t.refreshToken().isBlank();
        } catch (Exception e) { return false; }
    }

    public boolean accessTokenExpired() {
        try {
            AuthTokens t = store.load();
            return t == null || t.expiresAtEpochMs() <= System.currentTimeMillis();
        } catch (Exception e) {
            return true;
        }
    }

    public static String errorMessage(Response<?> response) {
        return ApiErrorMapper.from(response).getMessage();
    }
}
