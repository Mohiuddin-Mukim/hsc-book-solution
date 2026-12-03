package bd.hscsolution.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class PasswordResetDtos {
    private PasswordResetDtos() {}

    public record RequestOtpRequest(@NotBlank @Size(max = 320) String email) {}

    public record RequestOtpResponse(String challengeId, String message, long resendAfterSeconds) {}

    public record VerifyOtpRequest(
            @NotBlank @Size(max = 64) String challengeId,
            @NotBlank @Pattern(regexp = "^[0-9]{6}$", message = "OTP must be 6 digits") String otp) {}

    public record VerifyOtpResponse(String resetToken, long resetTokenExpiresInSeconds) {}

    public record ResetPasswordRequest(
            @NotBlank @Size(max = 4096) String resetToken,
            @NotBlank @Size(min = 8, max = 200) String newPassword) {}

    public record ResetPasswordResponse(String message) {}
}
