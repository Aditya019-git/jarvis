package com.jarvis.application;

import com.jarvis.auth.JarvisUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/applications")
public class ApplicationController {

    private final ApplicationService service;

    public ApplicationController(ApplicationService service) {
        this.service = service;
    }

    @GetMapping
    public List<Application> list(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @RequestParam(required = false) String company,
            @RequestParam(required = false) String jobTitle,
            @RequestParam(required = false) String profileId,
            @RequestParam(required = false) ApplicationMethod method,
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return service.listApplications(
                principal.getUserId(), company, jobTitle, profileId, method, status, fromDate, toDate);
    }

    @GetMapping("/summary")
    public Map<String, Object> summary(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return service.getDashboardSummary(principal.getUserId());
    }

    @GetMapping("/{id}")
    public Map<String, Object> detail(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        return service.getApplicationDetail(principal.getUserId(), id);
    }

    @PostMapping
    public Application createManual(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @Valid @RequestBody ApplicationService.CreateManualApplicationRequest req) {
        return service.createManualApplication(principal.getUserId(), principal.getEmail(), req);
    }

    @PatchMapping("/{id}")
    public Application update(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @RequestBody ApplicationService.UpdateApplicationRequest req) {
        return service.updateMetadata(principal.getUserId(), id, req);
    }

    @DeleteMapping("/{id}")
    public Map<String, String> delete(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        service.deleteApplication(principal.getUserId(), id);
        return Map.of("status", "deleted");
    }
}
