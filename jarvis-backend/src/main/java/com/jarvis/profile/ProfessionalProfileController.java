package com.jarvis.profile;

import com.jarvis.auth.JarvisUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/profiles")
public class ProfessionalProfileController {

    private final ProfessionalProfileService service;

    public ProfessionalProfileController(ProfessionalProfileService service) {
        this.service = service;
    }

    @GetMapping
    public List<ProfessionalProfile> list(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @RequestParam(defaultValue = "false") boolean activeOnly) {
        return service.listProfiles(principal.getUserId(), activeOnly);
    }

    @GetMapping("/{id}")
    public ProfessionalProfile get(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        return service.getProfile(principal.getUserId(), id);
    }

    @PostMapping
    public ProfessionalProfile create(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @Valid @RequestBody ProfessionalProfileService.ProfileUpsertRequest request) {
        return service.createProfile(principal.getUserId(), request);
    }

    @PutMapping("/{id}")
    public ProfessionalProfile update(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @Valid @RequestBody ProfessionalProfileService.ProfileUpsertRequest request) {
        return service.updateProfile(principal.getUserId(), id, request);
    }

    @PatchMapping("/{id}/archive")
    public ProfessionalProfile setArchived(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @RequestParam(defaultValue = "true") boolean archived) {
        return service.archiveProfile(principal.getUserId(), id, archived);
    }

    @DeleteMapping("/{id}")
    public Map<String, String> delete(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        service.deleteProfile(principal.getUserId(), id);
        return Map.of("status", "deleted");
    }
}
