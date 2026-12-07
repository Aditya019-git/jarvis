package com.jarvis.automation;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jarvis.ai.AiOrchestrationService;
import com.jarvis.ai.AiSchedulerService;
import com.jarvis.application.*;
import com.jarvis.auth.UserRole;
import com.jarvis.common.ApiException;
import com.jarvis.common.AuditService;
import com.jarvis.document.Document;
import com.jarvis.document.DocumentService;
import com.jarvis.document.DocumentVariant;
import com.jarvis.document.FileStorageService;
import com.jarvis.job.Job;
import com.jarvis.job.JobRepository;
import com.jarvis.profile.*;
import jakarta.validation.constraints.NotBlank;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * Assisted Career Website & Google Forms automation service (FR-058..FR-067, BR-006, AC-009, AC-014).
 * Never bypasses CAPTCHA/OTP/login/anti-bot checks and always gates final Submit behind explicit user approval.
 */
@Service
public class BrowserAutomationService {

    private final BrowserAutomationSessionRepository sessionRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationSubmissionRepository submissionRepository;
    private final ApplicationService applicationService;
    private final JobRepository jobRepository;
    private final PersonalProfileService personalProfileService;
    private final ProfessionalProfileService professionalProfileService;
    private final DocumentService documentService;
    private final FileStorageService storageService;
    private final AiOrchestrationService aiOrchestration;
    private final PlaywrightWorkerClient workerClient;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public BrowserAutomationService(
            BrowserAutomationSessionRepository sessionRepository,
            ApplicationRepository applicationRepository,
            ApplicationSubmissionRepository submissionRepository,
            ApplicationService applicationService,
            JobRepository jobRepository,
            PersonalProfileService personalProfileService,
            ProfessionalProfileService professionalProfileService,
            DocumentService documentService,
            FileStorageService storageService,
            AiOrchestrationService aiOrchestration,
            PlaywrightWorkerClient workerClient,
            AuditService auditService,
            ObjectMapper objectMapper) {
        this.sessionRepository = sessionRepository;
        this.applicationRepository = applicationRepository;
        this.submissionRepository = submissionRepository;
        this.applicationService = applicationService;
        this.jobRepository = jobRepository;
        this.personalProfileService = personalProfileService;
        this.professionalProfileService = professionalProfileService;
        this.documentService = documentService;
        this.storageService = storageService;
        this.aiOrchestration = aiOrchestration;
        this.workerClient = workerClient;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    public List<BrowserAutomationSession> listSessions(String userId) {
        return sessionRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public BrowserAutomationSession getOwnedSession(String userId, String sessionId) {
        return sessionRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> ApiException.notFound("Browser automation session not found"));
    }

    /**
     * Step 1 & 2 (Section 8.2): Inspect career/Google Form URL, detect blockers early, and AI-map + backend-validate fields.
     */
    @Transactional
    public Map<String, Object> inspectAndMapForm(String userId, String userEmail, UserRole role, InspectRequest req) {
        String url = req.targetUrl().trim();
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw ApiException.badRequest("Career or Google Form URL must start with http:// or https://");
        }

        // User explicitly selects profile & resume before inspection/filling (FR-061, BR-001, BR-002)
        ProfessionalProfile profile = professionalProfileService.getProfile(userId, req.profileId());
        Document resume = documentService.getUserDocument(userId, req.resumeDocumentId());
        PersonalDetails pd = personalProfileService.getOrCreatePersonalDetails(userId, userEmail, userEmail);
        List<EducationRecord> education = personalProfileService.listEducation(userId);
        List<ExperienceRecord> experience = personalProfileService.listExperience(userId);

        Job job = null;
        if (req.jobId() != null && !req.jobId().isBlank()) {
            job = jobRepository.findByIdAndUserId(req.jobId(), userId).orElse(null);
        }

        boolean isGoogleForm = url.contains("docs.google.com/forms") || url.contains("forms.gle") || url.contains("google-form");
        ApplicationMethod method = isGoogleForm ? ApplicationMethod.GOOGLE_FORM : ApplicationMethod.CAREER_WEBSITE;

        // Create Application record right away so everything is traceable
        Application app = new Application();
        app.setUserId(userId);
        app.setJobId(job != null ? job.getId() : null);
        app.setProfileId(profile.getId());
        app.setProfileNameSnapshot(profile.getProfileName());
        app.setResumeDocumentId(resume.getId());
        app.setCompanyName(firstNonBlank(req.companyName(), job != null ? job.getCompanyName() : null, "Career Portal"));
        app.setJobTitle(firstNonBlank(req.jobTitle(), job != null ? job.getJobTitle() : null, profile.getRoleType()));
        app.setJobDescriptionSnapshot(job != null ? job.getJobDescription() : null);
        app.setSourceType(job != null ? job.getSourceType().name() : method.name());
        app.setSourceUrl(job != null ? job.getSourceUrl() : url);
        app.setCareerUrl(url);
        app.setHrName(job != null ? job.getHrName() : null);
        app.setHrMobile(job != null ? job.getHrMobile() : null);
        app.setHrEmail(job != null ? job.getHrEmail() : null);
        app.setApplicationMethod(method);
        app.setStatus(ApplicationStatus.DRAFT);
        app.setChannelState(ChannelState.DRAFT_PREPARED);
        app = applicationRepository.save(app);

        // Prepare application-specific copy if requested (FR-027, FR-062)
        DocumentVariant variant = null;
        if (req.variantDocumentId() != null && !req.variantDocumentId().isBlank()) {
            variant = documentService.getUserVariant(userId, req.variantDocumentId());
        } else if ((req.customAttachmentFilename() != null && !req.customAttachmentFilename().isBlank())
                || (req.targetMaxSizeKb() != null && req.targetMaxSizeKb() > 0)
                || req.compressAttachment()) {
            variant = documentService.createApplicationCopy(
                    userId, userEmail, resume.getId(),
                    req.customAttachmentFilename(), req.targetMaxSizeKb(), null, req.compressAttachment(), app.getId());
        }
        app.setSubmittedDocumentVariantId(variant != null ? variant.getId() : null);
        app.setSubmittedFilename(variant != null ? variant.getGeneratedFilename() : resume.getOriginalFilename());
        app = applicationRepository.save(app);

        // Call Playwright worker to inspect page
        JsonNode workerResp = workerClient.inspect(url);
        String workerSessionId = workerResp.path("sessionId").asText(null);
        boolean blocked = workerResp.path("blocked").asBoolean(false);
        String blockerType = workerResp.path("blockerType").asText(null);
        String blockerMessage = workerResp.path("blockerMessage").asText(null);
        String inspectShotKey = storeScreenshotBase64(workerResp.path("screenshotBase64").asText(null), "inspect");

        BrowserAutomationSession session = new BrowserAutomationSession();
        session.setUserId(userId);
        session.setApplicationId(app.getId());
        session.setProfileId(profile.getId());
        session.setResumeDocumentId(resume.getId());
        session.setSubmittedVariantId(variant != null ? variant.getId() : null);
        session.setWorkerSessionId(workerSessionId);
        session.setTargetUrl(url);
        session.setSiteType(method.name());
        session.setInspectScreenshotKey(inspectShotKey);

        if (blocked) {
            // FR-065, FR-066: Pause immediately for manual intervention — NEVER bypass protections!
            session.setStatus("PAUSED_MANUAL_INTERVENTION");
            session.setBlockerType(blockerType);
            session.setBlockerMessage(blockerMessage);
            session = sessionRepository.save(session);

            app.setStatus(ApplicationStatus.READY_FOR_REVIEW);
            app.setChannelState(ChannelState.PAUSED_MANUAL_INTERVENTION);
            applicationRepository.save(app);

            return Map.of(
                    "session", session,
                    "application", app,
                    "blocked", true,
                    "blockerType", blockerType != null ? blockerType : "MANUAL_INTERVENTION_REQUIRED",
                    "blockerMessage", blockerMessage != null ? blockerMessage : "Website protection or login detected. Please complete manually."
            );
        }

        List<Map<String, Object>> detectedFields = objectMapper.convertValue(
                workerResp.path("fields"), new TypeReference<>() {});
        session.setDetectedFieldsJson(toJson(detectedFields));

        // AI-assisted field mapping + mandatory backend validation (FR-060)
        boolean includePortfolio = req.includePortfolio() == null || req.includePortfolio();
        AiSchedulerService.AiExecutionOutcome mapOutcome = aiOrchestration.mapAndValidateFormFields(
                userId, role, detectedFields, pd, education, experience, profile, includePortfolio);

        session.setProposedMappingsJson(toJson(mapOutcome.payload().path("mappings")));
        session.setStatus("MAPPED_AWAITING_FILL_REVIEW");
        session = sessionRepository.save(session);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("session", session);
        result.put("application", app);
        result.put("blocked", false);
        result.put("detectedFields", detectedFields);
        result.put("proposedMappings", mapOutcome.payload().path("mappings"));
        result.put("aiProvider", mapOutcome.provider());
        result.put("pageTitle", workerResp.path("pageTitle").asText(""));
        return result;
    }

    /**
     * Step 3 (Section 8.2): Fill user-reviewed fields and attach application-specific file copy, then pause for final preview!
     */
    @Transactional
    public Map<String, Object> fillAndPreview(String userId, String sessionId, FillRequest req) {
        BrowserAutomationSession session = getOwnedSession(userId, sessionId);
        if ("PAUSED_MANUAL_INTERVENTION".equals(session.getStatus())) {
            throw ApiException.badRequest("Session is paused due to website protection (" + session.getBlockerType() + "). Complete manually.");
        }
        if ("SUBMITTED".equals(session.getStatus())) {
            throw ApiException.conflict("This automation session has already been submitted.");
        }

        // Prepare file payload from application-specific variant (or selected original) — never mutating original
        Document sourceDoc = documentService.getUserDocument(userId, session.getResumeDocumentId());
        DocumentVariant variant = session.getSubmittedVariantId() != null
                ? documentService.getUserVariant(userId, session.getSubmittedVariantId()) : null;
        byte[] fileBytes = variant != null
                ? documentService.downloadVariantBytes(userId, variant.getId())
                : documentService.downloadOriginalBytes(userId, sourceDoc.getId());
        String filename = variant != null ? variant.getGeneratedFilename() : sourceDoc.getOriginalFilename();
        String mimeType = variant != null ? variant.getContentType() : sourceDoc.getContentType();

        Map<String, Object> fileUpload = Map.of(
                "filename", filename,
                "mimeType", mimeType,
                "contentBase64", Base64.getEncoder().encodeToString(fileBytes)
        );

        JsonNode fillResp = workerClient.fill(session.getWorkerSessionId(), req.approvedValues(), fileUpload);
        boolean blocked = fillResp.path("blocked").asBoolean(false);
        String previewKey = storeScreenshotBase64(fillResp.path("screenshotBase64").asText(null), "preview");

        session.setApprovedMappingsJson(toJson(req.approvedValues()));
        session.setPreviewScreenshotKey(previewKey);
        session.setUpdatedAt(Instant.now());

        Application app = applicationService.getOwned(userId, session.getApplicationId());
        if (blocked) {
            session.setStatus("PAUSED_MANUAL_INTERVENTION");
            session.setBlockerType(fillResp.path("blockerType").asText("MANUAL_INTERVENTION"));
            session.setBlockerMessage(fillResp.path("blockerMessage").asText("Manual intervention required during form fill."));
            app.setStatus(ApplicationStatus.READY_FOR_REVIEW);
            app.setChannelState(ChannelState.PAUSED_MANUAL_INTERVENTION);
        } else {
            session.setStatus("FILLED_AWAITING_APPROVAL");
            app.setStatus(ApplicationStatus.READY_FOR_REVIEW);
            app.setChannelState(ChannelState.FORM_FILLED_AWAITING_APPROVAL);
        }
        sessionRepository.save(session);
        applicationRepository.save(app);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("session", session);
        res.put("application", app);
        res.put("blocked", blocked);
        res.put("filledSummary", fillResp.path("filledSummary"));
        res.put("unsupportedControls", fillResp.path("unsupportedControls"));
        res.put("attachedFilename", filename);
        res.put("requiresExplicitSubmitApproval", true);
        return res;
    }

    /**
     * Step 4 (Section 8.2, FR-064, BR-006, AC-009): Explicit user approval gate before clicking Submit!
     */
    @Transactional
    public Map<String, Object> approveAndSubmit(String userId, String userEmail, String sessionId, ApproveSubmitRequest req) {
        if (!req.explicitUserApproval()) {
            throw ApiException.badRequest("Explicit user approval is strictly required before submitting any career form (FR-064/BR-006).");
        }
        BrowserAutomationSession session = getOwnedSession(userId, sessionId);
        if ("SUBMITTED".equals(session.getStatus())) {
            throw ApiException.conflict("This application form has already been submitted (duplicate prevented).");
        }
        if (!"FILLED_AWAITING_APPROVAL".equals(session.getStatus())) {
            throw ApiException.badRequest("Form must be filled and previewed before final approval (current state: " + session.getStatus() + ").");
        }

        Application app = applicationService.getOwned(userId, session.getApplicationId());
        ApplicationSubmission sub = new ApplicationSubmission();
        sub.setApplicationId(app.getId());
        sub.setUserId(userId);
        sub.setChannel(app.getApplicationMethod().name());
        sub.setRecipient(session.getTargetUrl());

        JsonNode submitResp = workerClient.submit(session.getWorkerSessionId(), true);
        String submittedShotKey = storeScreenshotBase64(submitResp.path("screenshotBase64").asText(null), "submitted");
        session.setSubmittedScreenshotKey(submittedShotKey);
        session.setUpdatedAt(Instant.now());

        boolean blocked = submitResp.path("blocked").asBoolean(false);
        boolean submitted = submitResp.path("submitted").asBoolean(false);
        String confirmationRef = submitResp.path("confirmationReference").asText(null);
        String message = submitResp.path("message").asText("");

        if (blocked) {
            session.setStatus("PAUSED_MANUAL_INTERVENTION");
            session.setBlockerType(submitResp.path("blockerType").asText("BLOCKED_ON_SUBMIT"));
            session.setBlockerMessage(submitResp.path("blockerMessage").asText("Blocked before submission; manual action required."));
            sessionRepository.save(session);

            app.setStatus(ApplicationStatus.READY_FOR_REVIEW);
            app.setChannelState(ChannelState.PAUSED_MANUAL_INTERVENTION);
            applicationRepository.save(app);

            sub.setResultStatus("PAUSED_MANUAL");
            sub.setErrorMessage(session.getBlockerMessage());
            submissionRepository.save(sub);

            return Map.of("status", "PAUSED_MANUAL_INTERVENTION", "session", session, "application", app, "message", session.getBlockerMessage());
        }

        if (submitted) {
            Instant now = Instant.now();
            session.setStatus("SUBMITTED");
            session.setConfirmationReference(confirmationRef);
            sessionRepository.save(session);

            app.setStatus(ApplicationStatus.SUBMITTED);
            app.setChannelState(ChannelState.CONFIRMED_APPLICATION);
            app.setConfirmationReference(confirmationRef);
            app.setAppliedAt(now);
            app.setUpdatedAt(now);
            applicationRepository.save(app);

            sub.setResultStatus("CONFIRMED_APPLICATION");
            sub.setConfirmationReference(confirmationRef);
            sub.setConfirmedAt(now);
            submissionRepository.save(sub);

            Document sourceDoc = documentService.getUserDocument(userId, session.getResumeDocumentId());
            DocumentVariant variant = session.getSubmittedVariantId() != null
                    ? documentService.getUserVariant(userId, session.getSubmittedVariantId()) : null;
            applicationService.recordSubmittedDocument(app, sourceDoc, variant);

            auditService.record(userId, userEmail, "CAREER_FORM_SUBMITTED", "Application", app.getId(), "SUCCESS",
                    "Submitted " + session.getTargetUrl() + " ref=" + confirmationRef);

            return Map.of(
                    "status", "SUBMITTED",
                    "confirmationReference", confirmationRef != null ? confirmationRef : "",
                    "message", message,
                    "session", session,
                    "application", app
            );
        }

        // Truthful failure state (AC-014 — never report false success)
        session.setStatus("FAILED");
        session.setBlockerMessage(message);
        sessionRepository.save(session);

        app.setStatus(ApplicationStatus.FAILED);
        app.setChannelState(ChannelState.FAILED);
        app.setUpdatedAt(Instant.now());
        applicationRepository.save(app);

        sub.setResultStatus("FAILED");
        sub.setErrorMessage(message);
        submissionRepository.save(sub);

        auditService.record(userId, userEmail, "CAREER_FORM_SUBMITTED", "Application", app.getId(), "FAILED", message);
        return Map.of("status", "FAILED", "message", message, "session", session, "application", app);
    }

    public byte[] loadScreenshot(String userId, String sessionId, String stage) {
        BrowserAutomationSession session = getOwnedSession(userId, sessionId);
        String key = switch (stage.toLowerCase(Locale.ROOT)) {
            case "inspect" -> session.getInspectScreenshotKey();
            case "preview" -> session.getPreviewScreenshotKey();
            case "submitted" -> session.getSubmittedScreenshotKey();
            default -> throw ApiException.badRequest("Invalid screenshot stage: " + stage);
        };
        if (key == null || key.isBlank()) {
            throw ApiException.notFound("Screenshot not available for stage: " + stage);
        }
        return storageService.load(key);
    }

    private String storeScreenshotBase64(String b64, String stage) {
        if (b64 == null || b64.isBlank()) return null;
        try {
            byte[] png = Base64.getDecoder().decode(b64);
            return storageService.store("automation/" + stage, "png", png);
        } catch (Exception e) {
            return null;
        }
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "[]";
        }
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }

    public record InspectRequest(
            String jobId,
            @NotBlank String targetUrl,
            @NotBlank String profileId,
            @NotBlank String resumeDocumentId,
            String variantDocumentId,
            String companyName,
            String jobTitle,
            String customAttachmentFilename,
            Integer targetMaxSizeKb,
            boolean compressAttachment,
            Boolean includePortfolio
    ) {}

    public record FillRequest(List<Map<String, Object>> approvedValues) {}

    public record ApproveSubmitRequest(boolean explicitUserApproval) {}
}
