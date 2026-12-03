package bd.hscsolution.student.auth;

import bd.hscsolution.student.network.ApiErrorMapper;
import bd.hscsolution.student.network.AuthApi;
import retrofit2.Response;

public final class AuthRepository {
    private final AuthApi api;
    private final AuthManager manager;

    public AuthRepository(AuthApi api, AuthManager manager) {
        this.api = api;
        this.manager = manager;
    }

    public AuthTokens login(String email, String password) throws Exception {
        Response<AuthApi.AuthResponse> r = api.login(new AuthApi.LoginRequest(email, password)).execute();
        if (!r.isSuccessful()) throw ApiErrorMapper.from(r);
        return manager.saveResponse(r.body());
    }

    public AuthApi.RegisterResponse register(String email, String password, String displayName, String version) throws Exception {
        Response<AuthApi.RegisterResponse> r = api.register(
                new AuthApi.RegisterRequest(email, password, displayName, version)).execute();
        if (!r.isSuccessful()) throw ApiErrorMapper.from(r);
        return r.body();
    }

    public AuthTokens refresh() throws Exception {
        AuthTokens current = manager.load();
        if (current == null) throw new IllegalStateException("Session expired. Please log in again.");
        Response<AuthApi.AuthResponse> r = api.refresh(new AuthApi.RefreshRequest(current.refreshToken())).execute();
        if (!r.isSuccessful()) {
            if (r.code() == 401 || r.code() == 403) manager.clear();
            throw ApiErrorMapper.from(r);
        }
        return manager.saveResponse(r.body());
    }


    public boolean restoreSession() throws Exception {
        AuthTokens current = manager.load();
        if (current == null) return false;
        long skew = 60_000L;
        if (current.expiresAtEpochMs() > System.currentTimeMillis() + skew) return true;
        try { refresh(); return true; }
        catch (bd.hscsolution.student.network.ApiException e) {
            if (e.error().httpCode() == 401 || e.error().httpCode() == 403) { manager.clear(); return false; }
            return true;
        } catch (java.io.IOException e) {
            return true;
        }
    }

    public AuthTokens googleLogin(String idToken) throws Exception {
        Response<AuthApi.AuthResponse> r = api.google(new AuthApi.GoogleLoginRequest(idToken)).execute();
        if (!r.isSuccessful()) throw ApiErrorMapper.from(r);
        return manager.saveResponse(r.body());
    }

    public void logout() {
        try {
            AuthTokens t = manager.load();
            if (t != null) api.logout(new AuthApi.RefreshRequest(t.refreshToken())).execute();
        } catch (Exception ignored) {
        } finally {
            manager.clear();
        }
    }

    public AuthApi.PasswordResetRequestResponse requestPasswordOtp(String email) throws Exception {
        Response<AuthApi.PasswordResetRequestResponse> r = api.requestPasswordOtp(new AuthApi.PasswordResetRequest(email)).execute();
        if (!r.isSuccessful()) throw ApiErrorMapper.from(r);
        return r.body();
    }

    public AuthApi.VerifyOtpResponse verifyPasswordOtp(String challengeId, String otp) throws Exception {
        Response<AuthApi.VerifyOtpResponse> r = api.verifyPasswordOtp(new AuthApi.VerifyOtpRequest(challengeId, otp)).execute();
        if (!r.isSuccessful()) throw ApiErrorMapper.from(r);
        return r.body();
    }

    public AuthApi.ResetPasswordResponse resetPassword(String resetToken, String newPassword) throws Exception {
        Response<AuthApi.ResetPasswordResponse> r = api.resetPassword(new AuthApi.ResetPasswordRequest(resetToken, newPassword)).execute();
        if (!r.isSuccessful()) throw ApiErrorMapper.from(r);
        return r.body();
    }

    public boolean hasSession() { return manager.hasSession(); }
}
