package com.jarvis.profile;

import com.jarvis.common.ApiException;
import com.jarvis.communication.ConnectedEmailAccountRepository;
import com.jarvis.document.DocumentRepository;
import jakarta.validation.constraints.NotBlank;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
public class ProfessionalProfileService {

    private final ProfessionalProfileRepository profileRepository;
    private final DocumentRepository documentRepository;
    private final ConnectedEmailAccountRepository emailAccountRepository;

    public ProfessionalProfileService(
            ProfessionalProfileRepository profileRepository,
            DocumentRepository documentRepository,
            ConnectedEmailAccountRepository emailAccountRepository) {
        this.profileRepository = profileRepository;
        this.documentRepository = documentRepository;
        this.emailAccountRepository = emailAccountRepository;
    }

    public List<ProfessionalProfile> listProfiles(String userId, boolean activeOnly) {
        return activeOnly
                ? profileRepository.findByUserIdAndStatusOrderByUpdatedAtDesc(userId, ProfileStatus.ACTIVE)
                : profileRepository.findByUserIdOrderByUpdatedAtDesc(userId);
    }

    public ProfessionalProfile getProfile(String userId, String profileId) {
        return profileRepository.findByIdAndUserId(profileId, userId)
                .orElseThrow(() -> ApiException.notFound("Professional profile not found"));
    }

    @Transactional
    public ProfessionalProfile createProfile(String userId, ProfileUpsertRequest req) {
        ProfessionalProfile profile = new ProfessionalProfile();
        profile.setUserId(userId);
        applyProfile(userId, profile, req);
        return profileRepository.save(profile);
    }

    @Transactional
    public ProfessionalProfile updateProfile(String userId, String profileId, ProfileUpsertRequest req) {
        ProfessionalProfile profile = getProfile(userId, profileId);
        applyProfile(userId, profile, req);
        profile.setUpdatedAt(Instant.now());
        return profileRepository.save(profile);
    }

    @Transactional
    public ProfessionalProfile archiveProfile(String userId, String profileId, boolean archived) {
        ProfessionalProfile profile = getProfile(userId, profileId);
        profile.setStatus(archived ? ProfileStatus.ARCHIVED : ProfileStatus.ACTIVE);
        profile.setUpdatedAt(Instant.now());
        return profileRepository.save(profile);
    }

    @Transactional
    public void deleteProfile(String userId, String profileId) {
        ProfessionalProfile profile = getProfile(userId, profileId);
        profileRepository.delete(profile);
    }

    private void applyProfile(String userId, ProfessionalProfile profile, ProfileUpsertRequest req) {
        profile.setProfileName(req.profileName().trim());
        profile.setRoleType(req.roleType().trim());
        profile.setExperienceCategory(req.experienceCategory() != null ? req.experienceCategory() : ExperienceCategory.FRESHER);
        profile.setHeadline(blankToNull(req.headline()));
        profile.setSummary(blankToNull(req.summary()));
        profile.setResponsibilities(blankToNull(req.responsibilities()));
        profile.setCertifications(blankToNull(req.certifications()));
        profile.setPreferredLocations(blankToNull(req.preferredLocations()));
        profile.setExpectedSalary(blankToNull(req.expectedSalary()));
        profile.setWorkModePreference(blankToNull(req.workModePreference()));
        profile.setContactEmail(blankToNull(req.contactEmail()));
        profile.setLinkedinUrl(blankToNull(req.linkedinUrl()));
        profile.setGithubUrl(blankToNull(req.githubUrl()));
        profile.setPortfolioUrl(blankToNull(req.portfolioUrl()));
        profile.setCurrentCtc(blankToNull(req.currentCtc()));
        profile.setNoticePeriod(blankToNull(req.noticePeriod()));
        profile.setTotalExperienceMonths(req.totalExperienceMonths());
        profile.setDefaultProfile(req.defaultProfile());

        // Validate ownership of preferred sender email account if set
        if (req.preferredSenderEmailAccountId() != null && !req.preferredSenderEmailAccountId().isBlank()) {
            emailAccountRepository.findByIdAndUserId(req.preferredSenderEmailAccountId().trim(), userId)
                    .orElseThrow(() -> ApiException.forbidden("Selected sender email account does not belong to current user"));
            profile.setPreferredSenderEmailAccountId(req.preferredSenderEmailAccountId().trim());
        } else {
            profile.setPreferredSenderEmailAccountId(null);
        }

        profile.getSkills().clear();
        if (req.skills() != null) {
            for (SkillDto s : req.skills()) {
                if (s.skillName() == null || s.skillName().isBlank()) continue;
                ProfileSkill ps = new ProfileSkill();
                ps.setProfile(profile);
                ps.setSkillName(s.skillName().trim());
                ps.setProficiency(s.proficiency());
                ps.setYearsOfExperience(s.yearsOfExperience());
                profile.getSkills().add(ps);
            }
        }

        profile.getProjects().clear();
        if (req.projects() != null) {
            for (ProjectDto p : req.projects()) {
                if (p.title() == null || p.title().isBlank()) continue;
                ProfileProject pp = new ProfileProject();
                pp.setProfile(profile);
                pp.setTitle(p.title().trim());
                pp.setRole(blankToNull(p.role()));
                pp.setDescription(blankToNull(p.description()));
                pp.setTechnologies(blankToNull(p.technologies()));
                pp.setProjectUrl(blankToNull(p.projectUrl()));
                pp.setHighlights(blankToNull(p.highlights()));
                profile.getProjects().add(pp);
            }
        }

        profile.getExperiences().clear();
        if (req.experiences() != null) {
            for (ExperienceDto ex : req.experiences()) {
                if (ex.organization() == null || ex.organization().isBlank()
                        || ex.designationOrRole() == null || ex.designationOrRole().isBlank()) continue;
                ProfileExperience pe = new ProfileExperience();
                pe.setProfile(profile);
                pe.setRecordType(ex.recordType() != null ? ex.recordType() : ExperienceRecordType.EMPLOYMENT);
                pe.setOrganization(ex.organization().trim());
                pe.setDesignationOrRole(ex.designationOrRole().trim());
                pe.setLocation(blankToNull(ex.location()));
                pe.setStartDate(ex.startDate());
                pe.setEndDate(ex.currentlyWorking() ? null : ex.endDate());
                pe.setCurrentlyWorking(ex.currentlyWorking());
                pe.setResponsibilities(blankToNull(ex.responsibilities()));
                pe.setTechnologies(blankToNull(ex.technologies()));
                pe.setProjectUrl(blankToNull(ex.projectUrl()));
                profile.getExperiences().add(pe);
            }
        }

        // Verify ownership of all associated documents (FR-022)
        List<String> validDocIds = new ArrayList<>();
        if (req.documentIds() != null) {
            for (String docId : req.documentIds()) {
                if (docId == null || docId.isBlank()) continue;
                documentRepository.findByIdAndUserId(docId, userId)
                        .orElseThrow(() -> ApiException.forbidden("Cannot associate document not owned by current user: " + docId));
                if (!validDocIds.contains(docId)) {
                    validDocIds.add(docId);
                }
            }
        }
        profile.getDocumentIds().clear();
        profile.getDocumentIds().addAll(validDocIds);
    }

    private String blankToNull(String val) {
        return (val == null || val.isBlank()) ? null : val.trim();
    }

    public record SkillDto(String skillName, String proficiency, Double yearsOfExperience) {}
    public record ProjectDto(String title, String role, String description, String technologies, String projectUrl, String highlights) {}
    public record ExperienceDto(
            ExperienceRecordType recordType,
            String organization,
            String designationOrRole,
            String location,
            LocalDate startDate,
            LocalDate endDate,
            boolean currentlyWorking,
            String responsibilities,
            String technologies,
            String projectUrl
    ) {}

    public record ProfileUpsertRequest(
            @NotBlank String profileName,
            @NotBlank String roleType,
            ExperienceCategory experienceCategory,
            String headline,
            String summary,
            String responsibilities,
            String certifications,
            String preferredLocations,
            String expectedSalary,
            String workModePreference,
            String contactEmail,
            String preferredSenderEmailAccountId,
            String linkedinUrl,
            String githubUrl,
            String portfolioUrl,
            String currentCtc,
            String noticePeriod,
            Integer totalExperienceMonths,
            boolean defaultProfile,
            List<SkillDto> skills,
            List<ProjectDto> projects,
            List<ExperienceDto> experiences,
            List<String> documentIds
    ) {}
}
