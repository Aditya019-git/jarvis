package com.jarvis.profile;

import com.jarvis.common.ApiException;
import jakarta.validation.constraints.NotBlank;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class UserProjectService {

    private final UserProjectRepository projectRepository;
    private final ProfessionalProfileService profileService;

    public UserProjectService(
            UserProjectRepository projectRepository,
            ProfessionalProfileService profileService) {
        this.projectRepository = projectRepository;
        this.profileService = profileService;
    }

    public List<UserProject> listProjects(String userId) {
        return projectRepository.findByUserIdOrderByUpdatedAtDesc(userId);
    }

    public List<UserProject> getProjectsByIds(String userId, List<String> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        List<UserProject> found = projectRepository.findByUserIdAndIdIn(userId, ids);
        Map<String, UserProject> byId = new HashMap<>();
        for (UserProject p : found) byId.put(p.getId(), p);
        List<UserProject> ordered = new ArrayList<>();
        for (String id : ids) {
            if (byId.containsKey(id)) ordered.add(byId.get(id));
        }
        return ordered;
    }

    @Transactional
    public UserProject createProject(String userId, ProjectUpsertRequest req) {
        UserProject p = new UserProject();
        p.setUserId(userId);
        applyFields(p, req);
        return projectRepository.save(p);
    }

    @Transactional
    public UserProject updateProject(String userId, String id, ProjectUpsertRequest req) {
        UserProject p = projectRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Project not found"));
        applyFields(p, req);
        p.setUpdatedAt(Instant.now());
        return projectRepository.save(p);
    }

    @Transactional
    public void deleteProject(String userId, String id) {
        UserProject p = projectRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Project not found"));
        projectRepository.delete(p);
    }

    /**
     * Convenience helper to import any projects already entered under Role Profiles
     * into the master Projects Bank without creating duplicates.
     */
    @Transactional
    public Map<String, Object> importFromRoleProfiles(String userId) {
        List<UserProject> existing = projectRepository.findByUserIdOrderByUpdatedAtDesc(userId);
        Set<String> existingTitles = new HashSet<>();
        for (UserProject up : existing) {
            if (up.getTitle() != null) existingTitles.add(up.getTitle().trim().toLowerCase(Locale.ROOT));
        }

        List<ProfessionalProfile> profiles = profileService.listProfiles(userId, false);
        int imported = 0;
        for (ProfessionalProfile prof : profiles) {
            if (prof.getProjects() == null) continue;
            for (ProfileProject pp : prof.getProjects()) {
                if (pp.getTitle() == null || pp.getTitle().isBlank()) continue;
                String norm = pp.getTitle().trim().toLowerCase(Locale.ROOT);
                if (existingTitles.contains(norm)) continue;

                UserProject up = new UserProject();
                up.setUserId(userId);
                up.setTitle(pp.getTitle().trim());
                up.setRole(blankToNull(pp.getRole()));
                up.setTechnologies(blankToNull(pp.getTechnologies()));
                up.setDetailedDescription(blankToNull(pp.getDescription()));
                up.setHighlights(blankToNull(pp.getHighlights()));
                String url = blankToNull(pp.getProjectUrl());
                if (url != null) {
                    if (url.toLowerCase(Locale.ROOT).contains("github.com")) {
                        up.setGithubUrl(url);
                    } else {
                        up.setLiveUrl(url);
                    }
                }
                projectRepository.save(up);
                existingTitles.add(norm);
                imported++;
            }
        }
        return Map.of("imported", imported, "totalProjects", existing.size() + imported);
    }

    private void applyFields(UserProject p, ProjectUpsertRequest req) {
        p.setTitle(req.title().trim());
        p.setRole(blankToNull(req.role()));
        p.setDuration(blankToNull(req.duration()));
        p.setTechnologies(blankToNull(req.technologies()));
        p.setGithubUrl(blankToNull(req.githubUrl()));
        p.setLiveUrl(blankToNull(req.liveUrl()));
        p.setDetailedDescription(blankToNull(req.detailedDescription()));
        p.setHighlights(blankToNull(req.highlights()));
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    public record ProjectUpsertRequest(
            @NotBlank String title,
            String role,
            String duration,
            String technologies,
            String githubUrl,
            String liveUrl,
            String detailedDescription,
            String highlights
    ) {}
}
