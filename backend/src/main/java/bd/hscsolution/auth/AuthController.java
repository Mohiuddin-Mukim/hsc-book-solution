package bd.hscsolution.auth;

import bd.hscsolution.security.AuthPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService service;

    public AuthController(AuthService service) {
        this.service = service;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthDtos.RegisterResponse> register(
            @Valid @RequestBody AuthDtos.RegisterRequest req, HttpServletRequest r) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.register(req, clientIp(r)));
    }

    @PostMapping("/login")
    public AuthDtos.LoginResponse login(@Valid @RequestBody AuthDtos.LoginRequest req, HttpServletRequest r, HttpServletResponse s) {
        var out = service.login(req, clientIp(r), r.getHeader("X-Client-Type"));
        if (out.refreshToken() != null) {
            s.addHeader("Set-Cookie", refreshCookie(out.refreshToken(), r));
        }
        return out;
    }

    @PostMapping("/google")
    public AuthDtos.LoginResponse google(@Valid @RequestBody AuthDtos.GoogleLoginRequest req, HttpServletRequest r, HttpServletResponse s) {
        var out = service.googleLogin(req, clientIp(r), r.getHeader("X-Client-Type"));
        if (out.refreshToken() != null) {
            s.addHeader("Set-Cookie", refreshCookie(out.refreshToken(), r));
        }
        return out;
    }

    @PostMapping("/refresh")
    public AuthDtos.LoginResponse refresh(@RequestBody(required = false) AuthDtos.RefreshRequest body, @CookieValue(name = "refresh_token", required = false) String cookie, HttpServletRequest r, HttpServletResponse s) {
        String raw = "ANDROID".equalsIgnoreCase(r.getHeader("X-Client-Type")) ? (body == null ? null : body.refreshToken()) : cookie;
        var out = service.refresh(raw);
        if (!"ANDROID".equalsIgnoreCase(r.getHeader("X-Client-Type"))) {
            s.addHeader("Set-Cookie", refreshCookie(out.refreshToken(), r));
            return new AuthDtos.LoginResponse(out.accessToken(), null, out.expiresAt(), out.userId(), out.email(), out.roles(), out.permissions(), out.preferredVersion());
        }
        return out;
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@RequestBody(required = false) AuthDtos.RefreshRequest body, @CookieValue(name = "refresh_token", required = false) String cookie, @AuthenticationPrincipal AuthPrincipal principal, HttpServletRequest r, HttpServletResponse s) {
        String raw = cookie != null ? cookie : (body == null ? null : body.refreshToken());
        service.logout(raw, principal == null ? null : UUID.fromString(principal.userId()));
        s.addHeader("Set-Cookie", refreshCookie("", r) + "; Max-Age=0");
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public AuthDtos.MeResponse me(@AuthenticationPrincipal AuthPrincipal p) {
        return service.me(UUID.fromString(p.userId()));
    }

    private String refreshCookie(String token, HttpServletRequest request) {
        boolean secure = request != null && request.isSecure();
        return "refresh_token=" + token + "; Path=/api/v1/auth; HttpOnly; SameSite=Lax" + (secure ? "; Secure" : "");
    }

    private String clientIp(HttpServletRequest r) {
        // X-Forwarded-For is attacker-controlled unless a trusted proxy sanitizes it.
        // Use the servlet remote address for rate-limit identity.
        return r.getRemoteAddr();
    }
}
