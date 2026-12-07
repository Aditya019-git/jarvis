package com.jarvis.automation;

import com.jarvis.auth.JarvisUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/automation")
public class BrowserAutomationController {

    private final BrowserAutomationService service;
    private final PlaywrightWorkerClient workerClient;

    public BrowserAutomationController(BrowserAutomationService service, PlaywrightWorkerClient workerClient) {
        this.service = service;
        this.workerClient = workerClient;
    }

    @GetMapping("/health")
    public Map<String, Object> workerHealth() {
        return Map.of("workerHealthy", workerClient.isHealthy());
    }

    @GetMapping("/sessions")
    public List<BrowserAutomationSession> list(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return service.listSessions(principal.getUserId());
    }

    @GetMapping("/sessions/{id}")
    public BrowserAutomationSession get(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        return service.getOwnedSession(principal.getUserId(), id);
    }

    @PostMapping("/sessions/inspect")
    public Map<String, Object> inspect(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @Valid @RequestBody BrowserAutomationService.InspectRequest req) {
        return service.inspectAndMapForm(principal.getUserId(), principal.getEmail(), principal.getRole(), req);
    }

    @PostMapping("/sessions/{id}/fill")
    public Map<String, Object> fill(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @RequestBody BrowserAutomationService.FillRequest req) {
        return service.fillAndPreview(principal.getUserId(), id, req);
    }

    @PostMapping("/sessions/{id}/submit")
    public Map<String, Object> submit(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @RequestBody BrowserAutomationService.ApproveSubmitRequest req) {
        return service.approveAndSubmit(principal.getUserId(), principal.getEmail(), id, req);
    }

    @GetMapping("/sessions/{id}/screenshots/{stage}")
    public ResponseEntity<byte[]> screenshot(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @PathVariable String stage) {
        byte[] png = service.loadScreenshot(principal.getUserId(), id, stage);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(png);
    }
}
