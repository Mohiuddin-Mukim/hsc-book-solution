package bd.hscsolution.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth/password-reset")
public class PasswordResetController {
    private final PasswordResetService service;
    public PasswordResetController(PasswordResetService service) { this.service = service; }

    @PostMapping("/request-otp")
    public PasswordResetDtos.RequestOtpResponse requestOtp(@Valid @RequestBody PasswordResetDtos.RequestOtpRequest req,
                                                            HttpServletRequest request) {
        return service.requestOtp(req.email(), clientIp(request));
    }

    @PostMapping("/verify-otp")
    public PasswordResetDtos.VerifyOtpResponse verifyOtp(@Valid @RequestBody PasswordResetDtos.VerifyOtpRequest req) {
        return service.verifyOtp(req.challengeId(), req.otp());
    }

    @PostMapping("/reset")
    public PasswordResetDtos.ResetPasswordResponse reset(@Valid @RequestBody PasswordResetDtos.ResetPasswordRequest req) {
        return service.resetPassword(req);
    }

    private String clientIp(HttpServletRequest r) {
        String x = r.getHeader("X-Forwarded-For");
        return x == null || x.isBlank() ? r.getRemoteAddr() : x.split(",")[0].trim();
    }
}
