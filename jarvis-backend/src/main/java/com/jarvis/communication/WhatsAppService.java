package com.jarvis.communication;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jarvis.ai.AiOrchestrationService;
import com.jarvis.ai.AiSchedulerService;
import com.jarvis.application.*;
import com.jarvis.auth.UserRole;
import com.jarvis.common.ApiException;
import com.jarvis.common.AuditService;
import com.jarvis.common.RateLimiterService;
import com.jarvis.config.JarvisProperties;
import com.jarvis.document.Document;
import com.jarvis.document.DocumentService;
import com.jarvis.document.DocumentType;
import com.jarvis.document.DocumentVariant;
import com.jarvis.job.Job;
import com.jarvis.job.JobRepository;
import com.jarvis.profile.PersonalDetails;
import com.jarvis.profile.PersonalProfileService;
import com.jarvis.profile.ProfessionalProfile;
import com.jarvis.profile.ProfessionalProfileService;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;

/**
 * WhatsApp communication workflow (FR-051..FR-057, BR-005, AC-008):
 * - Prefilled personal WhatsApp handoff (`https://wa.me/...`) where user attaches resume & presses WhatsApp's Send button.
 * - Truthful state machine: opening chat NEVER marks SUBMITTED; explicit user confirmation or Business API response is required.
 */
@Service
public class WhatsAppService {

    private final ApplicationRepository applicationRepository;
    private final ApplicationSubmissionRepository submissionRepository;
    private final ApplicationService applicationService;
    private final JobRepository jobRepository;
    private final PersonalProfileService personalProfileService;
    private final ProfessionalProfileService professionalProfileService;
    private final DocumentService documentService;
    private final AiOrchestrationService aiOrchestration;
    private final RateLimiterService rateLimiter;
    private final AuditService auditService;
    private final JarvisProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient = RestClient.create();

    public WhatsAppService(
            ApplicationRepository applicationRepository,
            ApplicationSubmissionRepository submissionRepository,
            ApplicationService applicationService,
            JobRepository jobRepository,
            PersonalProfileService personalProfileService,
            ProfessionalProfileService professionalProfileService,
            DocumentService documentService,
            AiOrchestrationService aiOrchestration,
            RateLimiterService rateLimiter,
            AuditService auditService,
            JarvisProperties properties,
            ObjectMapper objectMapper) {
        this.applicationRepository = applicationRepository;
        this.submissionRepository = submissionRepository;
        this.applicationService = applicationService;
        this.jobRepository = jobRepository;
        this.personalProfileService = personalProfileService;
        this.professionalProfileService = professionalProfileService;
        this.documentService = documentService;
        this.aiOrchestration = aiOrchestration;
        this.rateLimiter = rateLimiter;
        this.auditService = auditService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public boolean isBusinessApiConfigured() {
        return properties.getWhatsapp().getBusinessToken() != null
                && !properties.getWhatsapp().getBusinessToken().isBlank()
                && properties.getWhatsapp().getPhoneNumberId() != null
                && !properties.getWhatsapp().getPhoneNumberId().isBlank();
    }

    @Transactional
    public Map<String, Object> prepareWhatsAppDraft(String userId, String userEmail, UserRole role, PrepareWhatsAppRequest req) {
        PersonalDetails pd = personalProfileService.getOrCreatePersonalDetails(userId, userEmail, userEmail);
        ProfessionalProfile profile = professionalProfileService.getProfile(userId, req.profileId());
        Document resume = documentService.getUserDocument(userId, req.resumeDocumentId());
        List<Document> additionalDocs = resolveAdditionalDocuments(userId, resume.getId(), req.additionalDocumentIds());

        Job job = null;
        if (req.jobId() != null && !req.jobId().isBlank()) {
            job = jobRepository.findByIdAndUserId(req.jobId(), userId)
                    .orElseThrow(() -> ApiException.notFound("Job record not found"));
        }

        String company = firstNonBlank(req.companyName(), job != null ? job.getCompanyName() : null, "Company");
        String jobTitle = firstNonBlank(req.jobTitle(), job != null ? job.getJobTitle() : null, profile.getRoleType());
        String jd = firstNonBlank(req.jobDescription(), job != null ? job.getJobDescription() : null, "");
        String hrName = firstNonBlank(req.hrName(), job != null ? job.getHrName() : null, null);
        String hrMobile = firstNonBlank(req.hrMobile(), job != null ? job.getHrMobile() : null, null);

        boolean includePortfolio = req.includePortfolio() == null || req.includePortfolio();
        List<String> extraLabels = additionalDocs.stream()
                .map(d -> d.getDocumentType().name() + ": " + d.getOriginalFilename())
                .toList();
        AiSchedulerService.AiExecutionOutcome outcome = aiOrchestration.draftWhatsApp(
                userId, role, pd, profile, company, jobTitle, jd, hrName, includePortfolio, extraLabels);
        String message = outcome.payload().path("message").asText("");
        String handoffUrl = buildWaMeUrl(hrMobile, message);

        Application app = new Application();
        app.setUserId(userId);
        app.setJobId(job != null ? job.getId() : null);
        app.setProfileId(profile.getId());
        app.setProfileNameSnapshot(profile.getProfileName());
        app.setResumeDocumentId(resume.getId());
        app.setAdditionalDocumentIds(serializeIdList(additionalDocs.stream().map(Document::getId).toList()));
        app.setCompanyName(company);
        app.setJobTitle(jobTitle);
        app.setJobDescriptionSnapshot(jd);
        app.setSourceType(job != null ? job.getSourceType().name() : "MANUAL");
        app.setSourceUrl(job != null ? job.getSourceUrl() : null);
        app.setCareerUrl(job != null ? job.getApplicationUrl() : null);
        app.setHrName(hrName);
        app.setHrMobile(hrMobile);
        app.setHrEmail(job != null ? job.getHrEmail() : null);
        app.setApplicationMethod(ApplicationMethod.WHATSAPP);
        app.setStatus(ApplicationStatus.READY_FOR_REVIEW);
        app.setChannelState(ChannelState.MESSAGE_GENERATED);
        app.setDraftMessage(message);
        app.setWhatsappHandoffUrl(handoffUrl);
        app = applicationRepository.save(app);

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

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("application", app);
        out.put("handoffUrl", handoffUrl);
        out.put("businessApiConfigured", isBusinessApiConfigured());
        out.put("aiProvider", outcome.provider());
        out.put("aiModel", outcome.modelName());
        out.put("variant", variant);
        out.put("selectedAttachments", buildAttachmentMetadata(resume, variant, additionalDocs));
        out.put("instruction", "Download your selected resume/files, open WhatsApp Web, attach the file(s) in chat and press Send, then mark Submitted in Jarvis.");
        return out;
    }

    @Transactional
    public Map<String, Object> updateDraft(String userId, String applicationId, UpdateWhatsAppDraftRequest req) {
        Application app = applicationService.getOwned(userId, applicationId);
        if (req.hrMobile() != null) app.setHrMobile(req.hrMobile().trim());
        if (req.message() != null) app.setDraftMessage(req.message());
        if (req.variantDocumentId() != null && !req.variantDocumentId().isBlank()) {
            DocumentVariant v = documentService.getUserVariant(userId, req.variantDocumentId());
            app.setSubmittedDocumentVariantId(v.getId());
            app.setSubmittedFilename(v.getGeneratedFilename());
        }
        if (req.additionalDocumentIds() != null) {
            List<Document> extraDocs = resolveAdditionalDocuments(userId, app.getResumeDocumentId(), req.additionalDocumentIds());
            app.setAdditionalDocumentIds(serializeIdList(extraDocs.stream().map(Document::getId).toList()));
        }
        String handoffUrl = buildWaMeUrl(app.getHrMobile(), app.getDraftMessage());
        app.setWhatsappHandoffUrl(handoffUrl);
        app.setChannelState(ChannelState.DRAFT_PREPARED);
        app.setUpdatedAt(Instant.now());
        app = applicationRepository.save(app);
        return Map.of("application", app, "handoffUrl", handoffUrl);
    }

    /**
     * FR-056, Section 9: Opening WhatsApp chat transitions ONLY to WHATSAPP_CHAT_OPENED (still READY_FOR_REVIEW, NEVER SUBMITTED).
     */
    @Transactional
    public Application recordHandoffOpened(String userId, String applicationId) {
        rateLimiter.checkLimit("wa-handoff:" + userId, 30, 60);
        Application app = applicationService.getOwned(userId, applicationId);
        if (app.getHrMobile() == null || normalizePhoneDigits(app.getHrMobile()).length() < 10) {
            throw ApiException.badRequest("A valid HR mobile number (with country code, e.g. +91...) is required to open WhatsApp chat.");
        }
        String url = buildWaMeUrl(app.getHrMobile(), app.getDraftMessage());
        app.setWhatsappHandoffUrl(url);
        if (app.getStatus() == ApplicationStatus.DRAFT || app.getStatus() == ApplicationStatus.READY_FOR_REVIEW) {
            app.setStatus(ApplicationStatus.READY_FOR_REVIEW);
            app.setChannelState(ChannelState.WHATSAPP_CHAT_OPENED);
        }
        app.setUpdatedAt(Instant.now());
        return applicationRepository.save(app);
    }

    /**
     * FR-056, FR-057, AC-008: User explicitly confirms whether they pressed Send in WhatsApp or it failed/aborted.
     */
    @Transactional
    public Map<String, Object> confirmOutcome(String userId, String userEmail, String applicationId, ConfirmWhatsAppOutcomeRequest req) {
        Application app = applicationService.getOwned(userId, applicationId);
        Document sourceDoc = documentService.getUserDocument(userId, app.getResumeDocumentId());
        DocumentVariant variant = app.getSubmittedDocumentVariantId() != null
                ? documentService.getUserVariant(userId, app.getSubmittedDocumentVariantId()) : null;

        Instant now = Instant.now();
        ApplicationSubmission sub = new ApplicationSubmission();
        sub.setApplicationId(app.getId());
        sub.setUserId(userId);
        sub.setChannel("WHATSAPP_PERSONAL_HANDOFF");
        sub.setRecipient(app.getHrMobile());
        sub.setMessageBody(app.getDraftMessage());

        if (req.sent()) {
            sub.setResultStatus("USER_CONFIRMED_SENT");
            sub.setConfirmationReference(req.confirmationNotes() != null ? req.confirmationNotes() : "User confirmed sent in WhatsApp");
            sub.setConfirmedAt(now);
            submissionRepository.save(sub);

            app.setStatus(ApplicationStatus.SUBMITTED);
            app.setChannelState(ChannelState.CONFIRMED_APPLICATION);
            app.setAppliedAt(now);
            app.setConfirmationReference(sub.getConfirmationReference());
            if (req.confirmationNotes() != null && !req.confirmationNotes().isBlank()) {
                app.setNotes(req.confirmationNotes());
            }
            app.setUpdatedAt(now);
            applicationRepository.save(app);
            applicationService.recordSubmittedDocument(app, sourceDoc, variant);
            for (Document extra : resolveAdditionalDocuments(userId, sourceDoc.getId(), parseIdList(app.getAdditionalDocumentIds()))) {
                applicationService.recordSubmittedDocument(app, extra, null);
            }

            auditService.record(userId, userEmail, "WHATSAPP_CONFIRMED_SENT", "Application", app.getId(), "SUCCESS",
                    "User confirmed WhatsApp send to " + app.getHrMobile());
        } else {
            sub.setResultStatus("FAILED");
            sub.setErrorMessage(req.confirmationNotes() != null ? req.confirmationNotes() : "User reported WhatsApp message not sent");
            submissionRepository.save(sub);

            app.setStatus(ApplicationStatus.FAILED);
            app.setChannelState(ChannelState.FAILED);
            app.setUpdatedAt(now);
            applicationRepository.save(app);

            auditService.record(userId, userEmail, "WHATSAPP_NOT_SENT", "Application", app.getId(), "FAILED",
                    sub.getErrorMessage());
        }

        return Map.of("application", app, "submission", sub);
    }

    @Transactional
    public Map<String, Object> sendViaBusinessApi(String userId, String userEmail, String applicationId, boolean explicitUserConfirmation) {
        if (!explicitUserConfirmation) {
            throw ApiException.badRequest("Explicit user confirmation is required before sending via WhatsApp Business API.");
        }
        if (!isBusinessApiConfigured()) {
            throw ApiException.badRequest("WhatsApp Business Cloud API is not configured. Use the personal WhatsApp prefilled handoff workflow instead.");
        }
        Application app = applicationService.getOwned(userId, applicationId);
        String digits = normalizePhoneDigits(app.getHrMobile());
        if (digits.length() < 10) {
            throw ApiException.badRequest("Valid E.164 recipient mobile number is required.");
        }

        ApplicationSubmission sub = new ApplicationSubmission();
        sub.setApplicationId(app.getId());
        sub.setUserId(userId);
        sub.setChannel("WHATSAPP_BUSINESS_API");
        sub.setRecipient(digits);
        sub.setMessageBody(app.getDraftMessage());

        try {
            String resp = restClient.post()
                    .uri("https://graph.facebook.com/v21.0/{phoneId}/messages", properties.getWhatsapp().getPhoneNumberId())
                    .header("Authorization", "Bearer " + properties.getWhatsapp().getBusinessToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "messaging_product", "whatsapp",
                            "to", digits,
                            "type", "text",
                            "text", Map.of("body", app.getDraftMessage())
                    ))
                    .retrieve()
                    .body(String.class);
            JsonNode json = objectMapper.readTree(resp);
            String msgId = json.path("messages").path(0).path("id").asText("WA-BIZ-" + Instant.now().toEpochMilli());

            Instant now = Instant.now();
            sub.setResultStatus("API_CONFIRMED_SEND");
            sub.setConfirmationReference(msgId);
            sub.setConfirmedAt(now);
            submissionRepository.save(sub);

            app.setStatus(ApplicationStatus.SUBMITTED);
            app.setChannelState(ChannelState.API_CONFIRMED_SEND);
            app.setConfirmationReference(msgId);
            app.setAppliedAt(now);
            app.setUpdatedAt(now);
            applicationRepository.save(app);

            Document sourceDoc = documentService.getUserDocument(userId, app.getResumeDocumentId());
            DocumentVariant variant = app.getSubmittedDocumentVariantId() != null
                    ? documentService.getUserVariant(userId, app.getSubmittedDocumentVariantId()) : null;
            applicationService.recordSubmittedDocument(app, sourceDoc, variant);
            for (Document extra : resolveAdditionalDocuments(userId, sourceDoc.getId(), parseIdList(app.getAdditionalDocumentIds()))) {
                applicationService.recordSubmittedDocument(app, extra, null);
            }

            auditService.record(userId, userEmail, "WHATSAPP_BIZ_SENT", "Application", app.getId(), "SUCCESS", "msgId=" + msgId);
            return Map.of("status", "SUBMITTED", "application", app, "submission", sub);
        } catch (Exception ex) {
            sub.setResultStatus("FAILED");
            sub.setErrorMessage(ex.getMessage());
            submissionRepository.save(sub);
            app.setStatus(ApplicationStatus.FAILED);
            app.setChannelState(ChannelState.FAILED);
            applicationRepository.save(app);
            return Map.of("status", "FAILED", "error", ex.getMessage(), "application", app, "submission", sub);
        }
    }

    public String buildWaMeUrl(String phone, String message) {
        String digits = normalizePhoneDigits(phone);
        String encodedText = URLEncoder.encode(message == null ? "" : message, StandardCharsets.UTF_8)
                .replace("+", "%20");
        if (digits.isBlank()) {
            return "https://wa.me/?text=" + encodedText;
        }
        return "https://wa.me/" + digits + "?text=" + encodedText;
    }

    public String normalizePhoneDigits(String phone) {
        if (phone == null) return "";
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() == 10) {
            return "91" + digits; // Default India country code if 10-digit local mobile provided
        }
        return digits;
    }

    private List<Document> resolveAdditionalDocuments(String userId, String primaryResumeId, List<String> requestedIds) {
        if (requestedIds == null || requestedIds.isEmpty()) return List.of();
        Set<String> uniqueIds = new LinkedHashSet<>();
        for (String id : requestedIds) {
            if (id != null && !id.isBlank() && !id.equals(primaryResumeId)) {
                uniqueIds.add(id.trim());
            }
        }
        List<Document> docs = new ArrayList<>();
        for (String id : uniqueIds) {
            Document doc = documentService.getUserDocument(userId, id);
            if (doc.getDocumentType() == DocumentType.RESUME) {
                throw ApiException.badRequest(
                        "Only one Resume can be selected per application. Additional attachments must be Certificates, Cover Letters, Marksheets, or Other documents.");
            }
            docs.add(doc);
        }
        return docs;
    }

    private List<Map<String, Object>> buildAttachmentMetadata(Document resume, DocumentVariant variant, List<Document> additionalDocs) {
        List<Map<String, Object>> list = new ArrayList<>();
        Map<String, Object> primary = new LinkedHashMap<>();
        primary.put("id", resume.getId());
        primary.put("variantId", variant != null ? variant.getId() : null);
        primary.put("filename", variant != null ? variant.getGeneratedFilename() : resume.getOriginalFilename());
        primary.put("documentType", resume.getDocumentType().name());
        primary.put("sizeBytes", variant != null ? variant.getSizeBytes() : resume.getSizeBytes());
        primary.put("primary", true);
        primary.put("downloadPath", variant != null
                ? "/api/documents/variants/" + variant.getId() + "/download"
                : "/api/documents/" + resume.getId() + "/download");
        list.add(primary);

        for (Document doc : additionalDocs) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", doc.getId());
            item.put("variantId", null);
            item.put("filename", doc.getOriginalFilename());
            item.put("documentType", doc.getDocumentType().name());
            item.put("sizeBytes", doc.getSizeBytes());
            item.put("primary", false);
            item.put("downloadPath", "/api/documents/" + doc.getId() + "/download");
            list.add(item);
        }
        return list;
    }

    private String serializeIdList(List<String> ids) {
        if (ids == null || ids.isEmpty()) return null;
        return String.join(",", ids);
    }

    private List<String> parseIdList(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }

    public record PrepareWhatsAppRequest(
            String jobId,
            @NotBlank String profileId,
            @NotBlank String resumeDocumentId,
            String variantDocumentId,
            List<String> additionalDocumentIds,
            String companyName,
            String jobTitle,
            String jobDescription,
            String hrName,
            String hrMobile,
            String customAttachmentFilename,
            Integer targetMaxSizeKb,
            boolean compressAttachment,
            Boolean includePortfolio
    ) {}

    public record UpdateWhatsAppDraftRequest(
            String hrMobile,
            String message,
            String variantDocumentId,
            List<String> additionalDocumentIds
    ) {}

    public record ConfirmWhatsAppOutcomeRequest(
            boolean sent,
            String confirmationNotes
    ) {}
}
