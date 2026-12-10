package com.jarvis.profile;

import com.jarvis.auth.JarvisUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/me/projects")
public class UserProjectController {

    private final UserProjectService service;

    public UserProjectController(UserProjectService service) {
        this.service = service;
    }

    @GetMapping
    public List<UserProject> list(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return service.listProjects(principal.getUserId());
    }

    @PostMapping
    public UserProject create(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @Valid @RequestBody UserProjectService.ProjectUpsertRequest req) {
        return service.createProject(principal.getUserId(), req);
    }

    @PutMapping("/{id}")
    public UserProject update(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @Valid @RequestBody UserProjectService.ProjectUpsertRequest req) {
        return service.updateProject(principal.getUserId(), id, req);
    }

    @DeleteMapping("/{id}")
    public Map<String, String> delete(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        service.deleteProject(principal.getUserId(), id);
        return Map.of("status", "deleted");
    }

    @PostMapping("/import-from-profiles")
    public Map<String, Object> importFromProfiles(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return service.importFromRoleProfiles(principal.getUserId());
    }
}
