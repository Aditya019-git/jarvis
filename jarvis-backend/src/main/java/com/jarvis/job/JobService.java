package com.jarvis.job;

import com.fasterxml.jackson.databind.JsonNode;
import com.jarvis.ai.AiOrchestrationService;
import com.jarvis.ai.AiSchedulerService;
import com.jarvis.auth.UserRole;
import com.jarvis.common.ApiException;
import com.jarvis.common.EncryptionService;
import com.jarvis.document.DocumentProcessingService;
import com.jarvis.document.FileStorageService;
import com.jarvis.profile.ProfessionalProfile;
import com.jarvis.profile.ProfessionalProfileRepository;
import com.jarvis.profile.ProfileStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.*;

@Service
public class JobService {

    private final JobRepository jobRepository;
    private final ProfessionalProfileRepository profileRepository;
    private final AiOrchestrationService aiOrchestration;
    private final DocumentProcessingService processingService;
    private final FileStorageService storageService;
    private final EncryptionService encryptionService;

    public JobService(
            JobRepository jobRepository,
            ProfessionalProfileRepository profileRepository,
            AiOrchestrationService aiOrchestration,
            DocumentProcessingService processingService,
            FileStorageService storageService,
            EncryptionService encryptionService) {
        this.jobRepository = jobRepository;
        this.profileRepository = profileRepository;
        this.aiOrchestration = aiOrchestration;
        this.processingService = processingService;
        this.storageService = storageService;
        this.encryptionService = encryptionService;
    }

    public List<Job> listJobs(String userId) {
        return jobRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public Job getJob(String userId, String jobId) {
        return jobRepository.findByIdAndUserId(jobId, userId)
                .orElseThrow(() -> ApiException.notFound("Job record not found"));
    }

    @Transactional
    public Job intakeFromText(String userId, UserRole role, TextIntakeRequest req) {
        if (req.rawText() == null || req.rawText().isBlank()) {
            throw ApiException.badRequest("Job post text or job description is required");
        }
        JobSourceType sourceType = req.sourceType() != null ? req.sourceType() : JobSourceType.LINKEDIN_TEXT;
        AiSchedulerService.AiExecutionOutcome outcome =
                aiOrchestration.extractJobFromText(userId, role, req.rawText(), req.sourceUrl());

        Job job = new Job();
        job.setUserId(userId);
        job.setSourceType(sourceType);
        job.setSourceUrl(req.sourceUrl());
        job.setRawText(req.rawText());
        applyExtractedJson(job, outcome);
        return jobRepository.save(job);
    }

    @Transactional
    public Job intakeFromScreenshot(String userId, UserRole role, MultipartFile screenshot, String sourceUrl) {
        DocumentProcessingService.ValidatedFile validated = processingService.validateUpload(screenshot, true);
        String storageKey = storageService.store("job-screenshots", validated.extension(), validated.bytes());
        String sha = encryptionService.sha256Hex(validated.bytes());

        AiSchedulerService.AiExecutionOutcome outcome = aiOrchestration.extractJobFromScreenshot(
                userId, role, validated.bytes(), validated.contentType(), validated.originalFilename(), sha);

        Job job = new Job();
        job.setUserId(userId);
        job.setSourceType(JobSourceType.LINKEDIN_SCREENSHOT);
        job.setSourceUrl(sourceUrl);
        job.setScreenshotStorageKey(storageKey);
        applyExtractedJson(job, outcome);
        return jobRepository.save(job);
    }

    @Transactional
    public Job intakeFromUrl(String userId, UserRole role, UrlIntakeRequest req) {
        if (req.url() == null || req.url().isBlank()) {
            throw ApiException.badRequest("Career or Google Form URL is required");
        }
        String url = req.url().trim();
        boolean isGoogleForm = url.contains("docs.google.com/forms") || url.contains("forms.gle");

        Job job = new Job();
        job.setUserId(userId);
        job.setSourceType(isGoogleForm ? JobSourceType.GOOGLE_FORM : JobSourceType.CAREER_URL);
        job.setSourceUrl(url);
        job.setApplicationUrl(url);
        job.setCompanyName(req.companyName());
        job.setJobTitle(req.jobTitle());
        job.setRawText(req.pastedJd());
        job.setJobDescription(req.pastedJd());

        if (req.pastedJd() != null && !req.pastedJd().isBlank()) {
            AiSchedulerService.AiExecutionOutcome outcome =
                    aiOrchestration.extractJobFromText(userId, role, req.pastedJd(), url);
            applyExtractedJson(job, outcome);
            if (req.companyName() != null && !req.companyName().isBlank()) job.setCompanyName(req.companyName());
            if (req.jobTitle() != null && !req.jobTitle().isBlank()) job.setJobTitle(req.jobTitle());
            job.setApplicationUrl(url);
        }
        return jobRepository.save(job);
    }

    @Transactional
    public Job intakeFromJson(String userId, JobUpdateRequest req) {
        Job job = new Job();
        job.setUserId(userId);
        job.setSourceType(JobSourceType.MANUAL);
        job.setCompanyName(blankToNull(req.companyName()));
        job.setJobTitle(blankToNull(req.jobTitle()));
        job.setLocation(blankToNull(req.location()));
        job.setWorkMode(blankToNull(req.workMode()));
        job.setSkillsRequired(blankToNull(req.skillsRequired()));
        job.setExperienceRequired(blankToNull(req.experienceRequired()));
        job.setSalaryRange(blankToNull(req.salaryRange()));
        job.setJobDescription(blankToNull(req.jobDescription()));
        job.setHrName(blankToNull(req.hrName()));
        job.setHrMobile(blankToNull(req.hrMobile()));
        job.setHrEmail(blankToNull(req.hrEmail()));
        job.setApplicationUrl(blankToNull(req.applicationUrl()));
        job.setSourceUrl(blankToNull(req.sourceUrl()));
        job.setExtractionProvider("JSON_INPUT");
        job.setAiExtracted(false);
        return jobRepository.save(job);
    }

    @Transactional
    public Job updateJob(String userId, String jobId, JobUpdateRequest req) {
        Job job = getJob(userId, jobId);
        job.setCompanyName(blankToNull(req.companyName()));
        job.setJobTitle(blankToNull(req.jobTitle()));
        job.setLocation(blankToNull(req.location()));
        job.setWorkMode(blankToNull(req.workMode()));
        job.setSkillsRequired(blankToNull(req.skillsRequired()));
        job.setExperienceRequired(blankToNull(req.experienceRequired()));
        job.setSalaryRange(blankToNull(req.salaryRange()));
        job.setJobDescription(blankToNull(req.jobDescription()));
        job.setHrName(blankToNull(req.hrName()));
        job.setHrMobile(blankToNull(req.hrMobile()));
        job.setHrEmail(blankToNull(req.hrEmail()));
        job.setApplicationUrl(blankToNull(req.applicationUrl()));
        job.setSourceUrl(blankToNull(req.sourceUrl()));
        job.setUpdatedAt(Instant.now());
        return jobRepository.save(job);
    }

    @Transactional
    public void deleteJob(String userId, String jobId) {
        Job job = getJob(userId, jobId);
        jobRepository.delete(job);
    }

    public byte[] loadScreenshotBytes(String userId, String jobId) {
        Job job = getJob(userId, jobId);
        if (job.getScreenshotStorageKey() == null) {
            throw ApiException.notFound("No screenshot attached to this job");
        }
        return storageService.load(job.getScreenshotStorageKey());
    }

    /**
     * FR-039..FR-041: AI compares job requirements against user's active profiles and recommends ranked matches.
     * The user always makes the final profile selection.
     */
    public Map<String, Object> recommendProfiles(String userId, UserRole role, String jobId) {
        Job job = getJob(userId, jobId);
        List<ProfessionalProfile> activeProfiles =
                profileRepository.findByUserIdAndStatusOrderByUpdatedAtDesc(userId, ProfileStatus.ACTIVE);

        List<String> requiredSkills = parseSkillsCsv(job.getSkillsRequired());
        AiSchedulerService.AiExecutionOutcome outcome = aiOrchestration.recommendProfiles(
                userId, role, job.getJobTitle(), job.getCompanyName(),
                job.getJobDescription(), requiredSkills, job.getExperienceRequired(), activeProfiles);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("jobId", job.getId());
        res.put("provider", outcome.provider());
        res.put("model", outcome.modelName());
        res.put("cached", outcome.cached());
        res.put("recommendations", outcome.payload().path("recommendations"));
        res.put("note", "Recommendations are advisory only. Please explicitly select your profile and resume before applying.");
        return res;
    }

    private void applyExtractedJson(Job job, AiSchedulerService.AiExecutionOutcome outcome) {
        JsonNode p = outcome.payload();
        job.setCompanyName(textOrNull(p, "companyName"));
        job.setJobTitle(textOrNull(p, "jobTitle"));
        job.setLocation(textOrNull(p, "location"));
        job.setWorkMode(textOrNull(p, "workMode"));
        job.setExperienceRequired(textOrNull(p, "experienceRequired"));
        job.setSalaryRange(textOrNull(p, "salaryRange"));
        job.setJobDescription(textOrNull(p, "jobDescription"));
        job.setHrName(textOrNull(p, "hrName"));
        job.setHrMobile(textOrNull(p, "hrMobile"));
        job.setHrEmail(textOrNull(p, "hrEmail"));
        String extractedUrl = textOrNull(p, "applicationUrl");
        if (extractedUrl != null) {
            job.setApplicationUrl(extractedUrl);
        }

        List<String> skills = new ArrayList<>();
        if (p.has("skillsRequired") && p.get("skillsRequired").isArray()) {
            p.get("skillsRequired").forEach(n -> {
                String s = n.asText("").trim();
                if (!s.isBlank()) skills.add(s);
            });
        }
        job.setSkillsRequired(skills.isEmpty() ? null : String.join(", ", skills));

        List<String> warnings = new ArrayList<>();
        if (p.has("warnings") && p.get("warnings").isArray()) {
            p.get("warnings").forEach(n -> warnings.add(n.asText("")));
        }
        job.setExtractionWarnings(warnings.isEmpty() ? null : String.join(" | ", warnings));
        job.setAiExtracted("GEMINI".equals(outcome.provider()) || "CACHE".equals(outcome.provider()));
        job.setExtractionProvider(outcome.provider());
    }

    private String textOrNull(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) return null;
        String val = node.get(field).asText("").trim();
        return val.isBlank() ? null : val;
    }

    private String blankToNull(String s) {
        return (s == null || s.isBlank()) ? null : s.trim();
    }

    private List<String> parseSkillsCsv(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
    }

    public record TextIntakeRequest(String rawText, String sourceUrl, JobSourceType sourceType) {}
    public record UrlIntakeRequest(String url, String companyName, String jobTitle, String pastedJd) {}
    public record JobUpdateRequest(
            String companyName,
            String jobTitle,
            String location,
            String workMode,
            String skillsRequired,
            String experienceRequired,
            String salaryRange,
            String jobDescription,
            String hrName,
            String hrMobile,
            String hrEmail,
            String applicationUrl,
            String sourceUrl
    ) {}
}
