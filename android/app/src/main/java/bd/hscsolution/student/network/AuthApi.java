package bd.hscsolution.student.network;

import com.google.gson.annotations.SerializedName;
import java.time.Instant;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.Headers;
import retrofit2.http.POST;

public interface AuthApi {
    @POST("auth/register")
    Call<RegisterResponse> register(@Body RegisterRequest request);

    @Headers("X-Client-Type: ANDROID")
    @POST("auth/login")
    Call<AuthResponse> login(@Body LoginRequest request);

    @Headers("X-Client-Type: ANDROID")
    @POST("auth/google")
    Call<AuthResponse> google(@Body GoogleLoginRequest request);

    @Headers("X-Client-Type: ANDROID")
    @POST("auth/refresh")
    Call<AuthResponse> refresh(@Body RefreshRequest request);

    @Headers("X-Client-Type: ANDROID")
    @POST("auth/logout")
    Call<Void> logout(@Body RefreshRequest request);

    @POST("auth/password-reset/request-otp")
    Call<PasswordResetRequestResponse> requestPasswordOtp(@Body PasswordResetRequest request);

    @POST("auth/password-reset/verify-otp")
    Call<VerifyOtpResponse> verifyPasswordOtp(@Body VerifyOtpRequest request);

    @POST("auth/password-reset/reset")
    Call<ResetPasswordResponse> resetPassword(@Body ResetPasswordRequest request);

    record RegisterRequest(String email, String password, String displayName, String preferredVersion) {}
    record RegisterResponse(String userId, String email, String displayName, String status, String role, String preferredVersion) {}
    record LoginRequest(String email, String password) {}
    record RefreshRequest(String refreshToken) {}
    record GoogleLoginRequest(String idToken) {}
    record PasswordResetRequest(String email) {}
    record PasswordResetRequestResponse(String challengeId, String message, long resendAfterSeconds) {}
    record VerifyOtpRequest(String challengeId, String otp) {}
    record VerifyOtpResponse(String resetToken, long resetTokenExpiresInSeconds) {}
    record ResetPasswordRequest(String resetToken, String newPassword) {}
    record ResetPasswordResponse(String message) {}

    record AuthResponse(
            String accessToken,
            String refreshToken,
            @SerializedName("expiresAt") String expiresAtRaw,
            String userId,
            String email,
            List<String> roles,
            List<String> permissions,
            String preferredVersion) {

        public long expiresAt() {
            if (expiresAtRaw == null || expiresAtRaw.isBlank()) {
                return 0L;
            }
            try {
                return Instant.parse(expiresAtRaw).toEpochMilli();
            } catch (Exception e) {
                return Long.parseLong(expiresAtRaw);
            }
        }
    }
}
