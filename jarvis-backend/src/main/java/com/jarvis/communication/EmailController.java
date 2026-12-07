package com.jarvis.communication;

import com.jarvis.application.Application;
import com.jarvis.auth.JarvisUserPrincipal;
import com.jarvis.config.JarvisProperties;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/email")
public class EmailController {

    private final EmailService emailService;
    private final JarvisProperties properties;

    public EmailController(EmailService emailService, JarvisProperties properties) {
        this.emailService = emailService;
        this.properties = properties;
    }

    @GetMapping("/accounts")
    public List<ConnectedEmailAccount> listAccounts(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return emailService.listConnectedAccounts(principal.getUserId());
    }

    @GetMapping("/accounts/gmail/auth-url")
    public Map<String, Object> gmailAuthUrl(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return emailService.buildGmailAuthorizationUrl(principal.getUserId());
    }

    @GetMapping("/accounts/gmail/callback")
    public ResponseEntity<Void> gmailCallback(
            @RequestParam("code") String code,
            @RequestParam("state") String state) {
        emailService.handleGmailOAuthCallback(code, state);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(properties.getFrontendUrl() + "/apply?gmailConnected=true"))
                .build();
    }

    @PostMapping("/accounts/smtp")
    public ConnectedEmailAccount connectSmtp(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @Valid @RequestBody EmailService.ConnectSmtpRequest req) {
        return emailService.connectSmtpAccount(principal.getUserId(), principal.getEmail(), req);
    }

    @DeleteMapping("/accounts/{id}")
    public Map<String, String> disconnectAccount(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        emailService.disconnectAccount(principal.getUserId(), principal.getEmail(), id);
        return Map.of("status", "disconnected");
    }

    @PatchMapping("/accounts/{id}/reply-watch")
    public ConnectedEmailAccount toggleReplyWatch(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @RequestParam("enabled") boolean enabled) {
        return emailService.setReplyWatchEnabled(principal.getUserId(), principal.getEmail(), id, enabled);
    }

    @PostMapping("/draft")
    public Map<String, Object> prepareDraft(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @Valid @RequestBody EmailService.PrepareEmailDraftRequest req) {
        return emailService.prepareEmailDraft(principal.getUserId(), principal.getEmail(), principal.getRole(), req);
    }

    @PutMapping("/applications/{id}/draft")
    public Application updateDraft(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @RequestBody EmailService.UpdateEmailDraftRequest req) {
        return emailService.updateEmailDraft(principal.getUserId(), id, req);
    }

    @PostMapping("/applications/{id}/send")
    public Map<String, Object> confirmAndSend(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @RequestBody EmailService.SendEmailConfirmRequest req) {
        return emailService.confirmAndSendEmail(principal.getUserId(), principal.getEmail(), id, req);
    }
}
