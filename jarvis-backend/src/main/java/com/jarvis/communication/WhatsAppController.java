package com.jarvis.communication;

import com.jarvis.application.Application;
import com.jarvis.auth.JarvisUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/whatsapp")
public class WhatsAppController {

    private final WhatsAppService whatsAppService;

    public WhatsAppController(WhatsAppService whatsAppService) {
        this.whatsAppService = whatsAppService;
    }

    @GetMapping("/config")
    public Map<String, Object> config() {
        return Map.of(
                "personalHandoffEnabled", true,
                "businessApiConfigured", whatsAppService.isBusinessApiConfigured()
        );
    }

    @PostMapping("/draft")
    public Map<String, Object> prepareDraft(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @Valid @RequestBody WhatsAppService.PrepareWhatsAppRequest req) {
        return whatsAppService.prepareWhatsAppDraft(principal.getUserId(), principal.getEmail(), principal.getRole(), req);
    }

    @PutMapping("/applications/{id}/draft")
    public Map<String, Object> updateDraft(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @RequestBody WhatsAppService.UpdateWhatsAppDraftRequest req) {
        return whatsAppService.updateDraft(principal.getUserId(), id, req);
    }

    @PostMapping("/applications/{id}/handoff-opened")
    public Application recordHandoffOpened(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        return whatsAppService.recordHandoffOpened(principal.getUserId(), id);
    }

    @PostMapping("/applications/{id}/confirm")
    public Map<String, Object> confirmOutcome(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @RequestBody WhatsAppService.ConfirmWhatsAppOutcomeRequest req) {
        return whatsAppService.confirmOutcome(principal.getUserId(), principal.getEmail(), id, req);
    }

    @PostMapping("/applications/{id}/send-business")
    public Map<String, Object> sendViaBusiness(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @RequestBody Map<String, Boolean> body) {
        boolean confirmed = Boolean.TRUE.equals(body.get("explicitUserConfirmation"));
        return whatsAppService.sendViaBusinessApi(principal.getUserId(), principal.getEmail(), id, confirmed);
    }
}
