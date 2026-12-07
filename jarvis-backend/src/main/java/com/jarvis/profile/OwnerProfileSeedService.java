package com.jarvis.profile;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jarvis.auth.User;
import com.jarvis.auth.UserRegisteredEvent;
import com.jarvis.auth.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Idempotently seeds Owner profile data (Personal, Education, and Role Profiles) from seed/aditya_owner_seed.json
 * on backend startup and upon matching owner registration without overwriting user edits.
 */
@Service
public class OwnerProfileSeedService {

    private static final Logger log = LoggerFactory.getLogger(OwnerProfileSeedService.class);
    private static final String SEED_PATH = "seed/aditya_owner_seed.json";

    private final UserRepository userRepository;
    private final PersonalDetailsRepository personalDetailsRepository;
    private final EducationRecordRepository educationRepository;
    private final ProfessionalProfileRepository profileRepository;
    private final ProfessionalProfileService profileService;
    private final ObjectMapper objectMapper;

    public OwnerProfileSeedService(
            UserRepository userRepository,
            PersonalDetailsRepository personalDetailsRepository,
            EducationRecordRepository educationRepository,
            ProfessionalProfileRepository profileRepository,
            ProfessionalProfileService profileService,
            ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.personalDetailsRepository = personalDetailsRepository;
        this.educationRepository = educationRepository;
        this.profileRepository = profileRepository;
        this.profileService = profileService;
        this.objectMapper = objectMapper;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seedOnStartup() {
        try {
            JsonNode seed = loadSeedJson();
            if (seed == null) return;
            String ownerEmail = seed.path("ownerEmail").asText("").trim();
            if (ownerEmail.isBlank()) return;
            userRepository.findByEmailIgnoreCase(ownerEmail).ifPresent(user -> applySeedForUser(user, seed));
        } catch (Exception ex) {
            log.warn("Owner profile seed skipped: {}", ex.getMessage());
        }
    }

    @EventListener
    @Transactional
    public void onUserRegistered(UserRegisteredEvent event) {
        try {
            JsonNode seed = loadSeedJson();
            if (seed == null) return;
            String ownerEmail = seed.path("ownerEmail").asText("").trim();
            if (!ownerEmail.isBlank() && ownerEmail.equalsIgnoreCase(event.user().getEmail())) {
                applySeedForUser(event.user(), seed);
            }
        } catch (Exception ex) {
            log.warn("Owner profile registration seed skipped: {}", ex.getMessage());
        }
    }

    private void applySeedForUser(User user, JsonNode seed) {
        String userId = user.getId();

        // 1. Personal Details (fill blank fields only so existing edits are preserved)
        JsonNode pNode = seed.path("personal");
        if (pNode.isObject()) {
            PersonalDetails pd = personalDetailsRepository.findByUserId(userId).orElseGet(() -> {
                PersonalDetails created = new PersonalDetails();
                created.setUserId(userId);
                created.setEmail(user.getEmail());
                created.setFullName(user.getFullName());
                return created;
            });
            if (isBlank(pd.getFullName()) || pd.getFullName().equalsIgnoreCase("Aditya Pande")) {
                pd.setFullName(pNode.path("fullName").asText(pd.getFullName()));
            }
            if (isBlank(pd.getCurrentCity())) pd.setCurrentCity(textOrNull(pNode, "currentCity"));
            if (isBlank(pd.getPreferredLocations())) pd.setPreferredLocations(textOrNull(pNode, "preferredLocations"));
            if (isBlank(pd.getNationality())) pd.setNationality(textOrNull(pNode, "nationality"));
            pd.setUpdatedAt(Instant.now());
            personalDetailsRepository.save(pd);
        }

        // 2. Shared Education Records (skip if qualification already exists)
        Set<String> existingQuals = educationRepository.findByUserIdOrderByPassingYearDesc(userId)
                .stream()
                .map(e -> e.getQualification().trim().toLowerCase())
                .collect(Collectors.toSet());
        int eduAdded = 0;
        if (seed.path("education").isArray()) {
            for (JsonNode e : seed.path("education")) {
                String qual = e.path("qualification").asText("").trim();
                if (qual.isBlank() || existingQuals.contains(qual.toLowerCase())) continue;
                EducationRecord rec = new EducationRecord();
                rec.setUserId(userId);
                rec.setQualification(qual);
                rec.setInstitution(e.path("institution").asText(""));
                rec.setFieldOfStudy(textOrNull(e, "fieldOfStudy"));
                rec.setStartYear(e.hasNonNull("startYear") ? e.get("startYear").asInt() : null);
                rec.setPassingYear(e.hasNonNull("passingYear") ? e.get("passingYear").asInt() : null);
                rec.setGradeType(e.path("gradeType").asText("CGPA"));
                rec.setMarksValue(e.path("marksValue").asText(""));
                rec.setLocation(textOrNull(e, "location"));
                rec.setAchievements(textOrNull(e, "achievements"));
                educationRepository.save(rec);
                eduAdded++;
            }
        }

        // 3. Role-Specific Profiles (skip if profileName already exists)
        Set<String> existingNames = profileRepository.findByUserIdOrderByUpdatedAtDesc(userId)
                .stream()
                .map(p -> p.getProfileName().trim().toLowerCase())
                .collect(Collectors.toSet());
        int profilesAdded = 0;
        if (seed.path("profiles").isArray()) {
            for (JsonNode p : seed.path("profiles")) {
                String profileName = p.path("profileName").asText("").trim();
                if (profileName.isBlank() || existingNames.contains(profileName.toLowerCase())) continue;

                List<ProfessionalProfileService.SkillDto> skills = new ArrayList<>();
                if (p.path("skills").isArray()) {
                    for (JsonNode s : p.path("skills")) {
                        skills.add(new ProfessionalProfileService.SkillDto(
                                s.path("skillName").asText(),
                                textOrNull(s, "proficiency"),
                                s.hasNonNull("yearsOfExperience") ? s.get("yearsOfExperience").asDouble() : null
                        ));
                    }
                }

                List<ProfessionalProfileService.ProjectDto> projects = new ArrayList<>();
                if (p.path("projects").isArray()) {
                    for (JsonNode pr : p.path("projects")) {
                        projects.add(new ProfessionalProfileService.ProjectDto(
                                pr.path("title").asText(),
                                textOrNull(pr, "role"),
                                textOrNull(pr, "description"),
                                textOrNull(pr, "technologies"),
                                textOrNull(pr, "projectUrl"),
                                textOrNull(pr, "highlights")
                        ));
                    }
                }

                List<ProfessionalProfileService.ExperienceDto> experiences = new ArrayList<>();
                if (p.path("experiences").isArray()) {
                    for (JsonNode ex : p.path("experiences")) {
                        ExperienceRecordType type = ExperienceRecordType.valueOf(
                                ex.path("recordType").asText("EMPLOYMENT").toUpperCase());
                        experiences.add(new ProfessionalProfileService.ExperienceDto(
                                type,
                                ex.path("organization").asText(),
                                ex.path("designationOrRole").asText(),
                                textOrNull(ex, "location"),
                                parseDate(textOrNull(ex, "startDate")),
                                parseDate(textOrNull(ex, "endDate")),
                                ex.path("currentlyWorking").asBoolean(false),
                                textOrNull(ex, "responsibilities"),
                                textOrNull(ex, "technologies"),
                                textOrNull(ex, "projectUrl")
                        ));
                    }
                }

                ExperienceCategory cat = ExperienceCategory.valueOf(
                        p.path("experienceCategory").asText("FRESHER").toUpperCase());

                ProfessionalProfileService.ProfileUpsertRequest req = new ProfessionalProfileService.ProfileUpsertRequest(
                        profileName,
                        p.path("roleType").asText(profileName),
                        cat,
                        textOrNull(p, "headline"),
                        textOrNull(p, "summary"),
                        textOrNull(p, "responsibilities"),
                        textOrNull(p, "certifications"),
                        textOrNull(p, "preferredLocations"),
                        textOrNull(p, "expectedSalary"),
                        textOrNull(p, "workModePreference"),
                        textOrNull(p, "contactEmail"),
                        null,
                        textOrNull(p, "linkedinUrl"),
                        textOrNull(p, "githubUrl"),
                        textOrNull(p, "portfolioUrl"),
                        textOrNull(p, "currentCtc"),
                        textOrNull(p, "noticePeriod"),
                        p.hasNonNull("totalExperienceMonths") ? p.get("totalExperienceMonths").asInt() : null,
                        p.path("defaultProfile").asBoolean(false),
                        skills,
                        projects,
                        experiences,
                        List.of()
                );
                profileService.createProfile(userId, req);
                profilesAdded++;
            }
        }

        if (eduAdded > 0 || profilesAdded > 0) {
            log.info("[Jarvis Seed] Loaded {} education record(s) and {} role profile(s) for owner {}",
                    eduAdded, profilesAdded, user.getEmail());
        }
    }

    private JsonNode loadSeedJson() {
        ClassPathResource res = new ClassPathResource(SEED_PATH);
        if (!res.exists()) return null;
        try (InputStream is = res.getInputStream()) {
            return objectMapper.readTree(is);
        } catch (Exception e) {
            log.warn("Could not read seed file {}: {}", SEED_PATH, e.getMessage());
            return null;
        }
    }

    private String textOrNull(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) return null;
        String v = node.get(field).asText("").trim();
        return v.isBlank() ? null : v;
    }

    private boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    private LocalDate parseDate(String iso) {
        if (iso == null || iso.isBlank()) return null;
        try {
            return LocalDate.parse(iso);
        } catch (Exception e) {
            return null;
        }
    }
}
