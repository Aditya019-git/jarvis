package com.jarvis.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    public AuthService.AuthResponse register(
            @Valid @RequestBody AuthService.RegisterRequest req,
            HttpServletRequest httpReq) {
        return authService.register(req, httpReq.getHeader("User-Agent"), httpReq.getRemoteAddr());
    }

    @PostMapping("/login")
    public AuthService.AuthResponse login(
            @Valid @RequestBody AuthService.LoginRequest req,
            HttpServletRequest httpReq) {
        return authService.login(req, httpReq.getHeader("User-Agent"), httpReq.getRemoteAddr());
    }

    @PostMapping("/logout")
    public Map<String, String> logout(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        authService.logout(principal);
        return Map.of("status", "logged_out");
    }

    @GetMapping("/me")
    public AuthService.UserSummary me(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return authService.getCurrentUser(principal.getUserId());
    }

    @GetMapping("/sessions")
    public List<UserSession> sessions(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return authService.listSessions(principal.getUserId());
    }

    @DeleteMapping("/sessions/{sessionId}")
    public Map<String, String> revokeSession(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String sessionId) {
        authService.revokeSession(principal.getUserId(), sessionId);
        return Map.of("status", "revoked");
    }

    @PostMapping("/password-reset/request")
    public Map<String, Object> requestPasswordReset(@Valid @RequestBody AuthService.PasswordResetRequestDto req) {
        return authService.requestPasswordReset(req.email());
    }

    @PostMapping("/password-reset/confirm")
    public Map<String, String> confirmPasswordReset(@Valid @RequestBody AuthService.PasswordResetConfirmDto req) {
        authService.confirmPasswordReset(req.token(), req.newPassword());
        return Map.of("status", "password_updated");
    }

    @GetMapping("/export")
    public Map<String, Object> exportData(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return authService.exportUserData(principal.getUserId());
    }

    @DeleteMapping("/account")
    public Map<String, String> deleteAccount(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        authService.deleteOwnAccount(principal.getUserId(), principal.getEmail());
        return Map.of("status", "account_deleted");
    }
}
