package com.jarvis.document;

import com.fasterxml.jackson.databind.JsonNode;
import com.jarvis.ai.AiOrchestrationService;
import com.jarvis.ai.AiSchedulerService;
import com.jarvis.auth.UserRole;
import com.jarvis.automation.PlaywrightWorkerClient;
import com.jarvis.common.ApiException;
import com.jarvis.common.AuditService;
import com.jarvis.common.EncryptionService;
import com.jarvis.common.RateLimiterService;
import com.jarvis.job.Job;
import com.jarvis.job.JobRepository;
import com.jarvis.profile.EducationRecord;
import com.jarvis.profile.PersonalDetails;
import com.jarvis.profile.PersonalProfileService;
import com.jarvis.profile.ProfessionalProfile;
import com.jarvis.profile.ProfessionalProfileService;
import com.jarvis.profile.UserProject;
import com.jarvis.profile.UserProjectService;
import jakarta.validation.constraints.NotBlank;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.util.*;

/**
 * Custom JD-Tailored Resume Builder:
 * - Reads the user's selected immutable original resume (text + page-1 visual PNG snapshot for layout reference).
 * - Uses Gemini multimodal AI to tailor the resume to the target JD while preserving the original resume's format.
 * - Renders the approved/edited HTML to a crisp A4 PDF via Playwright Chromium (with PDFBox fallback),
 *   saves it as an application-specific DocumentVariant without ever mutating the original upload (BR-007).
 */
@Service
public class ResumeBuilderService {

    private static final Logger log = LoggerFactory.getLogger(ResumeBuilderService.class);

    private final DocumentService documentService;
    private final DocumentRepository documentRepository;
    private final DocumentVariantRepository variantRepository;
    private final DocumentProcessingService processingService;
    private final FileStorageService storageService;
    private final EncryptionService encryptionService;
    private final JobRepository jobRepository;
    private final PersonalProfileService personalProfileService;
    private final ProfessionalProfileService professionalProfileService;
    private final UserProjectService userProjectService;
    private final AiOrchestrationService aiOrchestration;
    private final PlaywrightWorkerClient workerClient;
    private final RateLimiterService rateLimiter;
    private final AuditService auditService;

    public ResumeBuilderService(
            DocumentService documentService,
            DocumentRepository documentRepository,
            DocumentVariantRepository variantRepository,
            DocumentProcessingService processingService,
            FileStorageService storageService,
            EncryptionService encryptionService,
            JobRepository jobRepository,
            PersonalProfileService personalProfileService,
            ProfessionalProfileService professionalProfileService,
            UserProjectService userProjectService,
            AiOrchestrationService aiOrchestration,
            PlaywrightWorkerClient workerClient,
            RateLimiterService rateLimiter,
            AuditService auditService) {
        this.documentService = documentService;
        this.documentRepository = documentRepository;
        this.variantRepository = variantRepository;
        this.processingService = processingService;
        this.storageService = storageService;
        this.encryptionService = encryptionService;
        this.jobRepository = jobRepository;
        this.personalProfileService = personalProfileService;
        this.professionalProfileService = professionalProfileService;
        this.userProjectService = userProjectService;
        this.aiOrchestration = aiOrchestration;
        this.workerClient = workerClient;
        this.rateLimiter = rateLimiter;
        this.auditService = auditService;
    }

    public Map<String, Object> generateTailoredResume(
            String userId, String userEmail, UserRole role, GenerateTailoredResumeRequest req) {
        rateLimiter.checkLimit("resume-builder:" + userId, 15, 60);

        Document sourceDoc = documentService.getUserDocument(userId, req.resumeDocumentId());
        byte[] origBytes = documentService.downloadOriginalBytes(userId, sourceDoc.getId());
        String originalText = processingService.extractTextFromDocument(
                origBytes, sourceDoc.getOriginalFilename(), sourceDoc.getContentType());
        byte[] pageOnePng = "application/pdf".equalsIgnoreCase(sourceDoc.getContentType())
                ? processingService.renderFirstPagePng(origBytes)
                : null;

        PersonalDetails pd = personalProfileService.getOrCreatePersonalDetails(userId, userEmail, userEmail);
        List<EducationRecord> education = personalProfileService.listEducation(userId);

        ProfessionalProfile profile = null;
        if (req.profileId() != null && !req.profileId().isBlank()) {
            profile = professionalProfileService.getProfile(userId, req.profileId());
        }

        Job job = null;
        if (req.jobId() != null && !req.jobId().isBlank()) {
            job = jobRepository.findByIdAndUserId(req.jobId(), userId)
                    .orElseThrow(() -> ApiException.notFound("Target job not found"));
        }

        String companyName = firstNonBlank(req.companyName(), job != null ? job.getCompanyName() : null, "");
        String jobTitle = firstNonBlank(req.jobTitle(), job != null ? job.getJobTitle() : null,
                profile != null ? profile.getRoleType() : "Target Role");
        String requiredSkills = firstNonBlank(req.skillsRequired(), job != null ? job.getSkillsRequired() : null, "");
        String jobDescription = firstNonBlank(req.jobDescription(), job != null ? job.getJobDescription() : null, "");

        List<UserProject> selectedProjects = userProjectService.getProjectsByIds(userId, req.projectIds());
        List<String> curatedSkills = req.selectedSkills() != null
                ? req.selectedSkills().stream().filter(s -> s != null && !s.isBlank()).map(String::trim).distinct().toList()
                : List.of();

        if (jobDescription.isBlank()
                && requiredSkills.isBlank()
                && (req.customInstructions() == null || req.customInstructions().isBlank())
                && selectedProjects.isEmpty()
                && curatedSkills.isEmpty()) {
            throw ApiException.badRequest("Select a Target Job, paste a JD / Required Skills, or choose Projects / Skills to build your custom resume.");
        }

        boolean includePortfolio = req.includePortfolio() == null || req.includePortfolio();
        AiSchedulerService.AiExecutionOutcome outcome = aiOrchestration.tailorResumeForJob(
                userId, role, pd, profile, education, selectedProjects, curatedSkills,
                originalText, pageOnePng,
                companyName, jobTitle, requiredSkills, jobDescription,
                req.customInstructions(), includePortfolio);

        JsonNode p = outcome.payload();
        String resumeHtml = sanitizeResumeHtml(p.path("resumeHtml").asText(""));
        if (resumeHtml.isBlank()) {
            throw ApiException.badRequest("Unable to generate tailored resume HTML. Please try again.");
        }

        String suggestedFilename = p.path("suggestedFilename").asText("").trim();
        if (suggestedFilename.isBlank()) {
            suggestedFilename = buildDefaultFilename(pd.getFullName(), companyName, jobTitle);
        } else if (!suggestedFilename.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            suggestedFilename = suggestedFilename + ".pdf";
        }
        suggestedFilename = processingService.sanitizeFilename(suggestedFilename);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("sourceDocumentId", sourceDoc.getId());
        result.put("sourceFilename", sourceDoc.getOriginalFilename());
        result.put("suggestedFilename", suggestedFilename);
        result.put("resumeHtml", resumeHtml);
        result.put("atsMatchScoreBefore", p.path("atsMatchScoreBefore").asInt(68));
        result.put("atsMatchScoreAfter", p.path("atsMatchScoreAfter").asInt(88));
        result.put("addedKeywords", toStringList(p.path("addedKeywords")));
        result.put("missingJdSkills", toStringList(p.path("missingJdSkills")));
        result.put("tailoringSummary", toStringList(p.path("tailoringSummary")));
        result.put("originalLayoutReferenced", pageOnePng != null);
        result.put("aiProvider", outcome.provider());
        result.put("aiModel", outcome.modelName());
        return result;
    }

    /**
     * Render user-reviewed HTML into an A4 PDF and persist as an application-specific DocumentVariant (original untouched!).
     */
    @Transactional
    public Map<String, Object> saveTailoredResumePdf(
            String userId, String userEmail, SaveTailoredResumeRequest req) {
        Document sourceDoc = documentService.getUserDocument(userId, req.sourceDocumentId());
        String cleanHtml = sanitizeResumeHtml(req.resumeHtml());
        if (cleanHtml.isBlank()) {
            throw ApiException.badRequest("Tailored resume HTML content cannot be empty.");
        }

        byte[] pdfBytes;
        String rendererUsed;
        try {
            pdfBytes = workerClient.renderPdfFromHtml(cleanHtml);
            rendererUsed = "PLAYWRIGHT_A4_PDF";
        } catch (Exception ex) {
            log.warn("Playwright PDF render unavailable ({}), using PDFBox fallback renderer", ex.getMessage());
            pdfBytes = renderHtmlFallbackWithPdfBox(cleanHtml);
            rendererUsed = "PDFBOX_FALLBACK";
        }

        boolean compressionApplied = false;
        if (req.compress() || (req.targetMaxSizeKb() != null && req.targetMaxSizeKb() > 0)) {
            DocumentProcessingService.CompressionResult comp = processingService.processVariantBytes(
                    pdfBytes, "application/pdf", "pdf", req.targetMaxSizeKb(), null);
            pdfBytes = comp.bytes();
            compressionApplied = comp.compressionApplied();
        }

        String extractedCheck = processingService.extractTextFromPdfBytes(pdfBytes);
        boolean readable = extractedCheck != null && !extractedCheck.isBlank();

        String desiredName = (req.desiredFilename() != null && !req.desiredFilename().isBlank())
                ? processingService.sanitizeFilename(req.desiredFilename().trim())
                : "Tailored_" + sourceDoc.getOriginalFilename();
        if (!desiredName.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            int dot = desiredName.lastIndexOf('.');
            desiredName = (dot > 0 ? desiredName.substring(0, dot) : desiredName) + ".pdf";
        }

        String variantKey = storageService.store("variants", "pdf", pdfBytes);
        String checksum = encryptionService.sha256Hex(pdfBytes);

        DocumentVariant variant = new DocumentVariant();
        variant.setUserId(userId);
        variant.setSourceDocumentId(sourceDoc.getId());
        variant.setApplicationId(req.applicationId());
        variant.setGeneratedFilename(desiredName);
        variant.setStorageKey(variantKey);
        variant.setContentType("application/pdf");
        variant.setSizeBytes(pdfBytes.length);
        variant.setChecksumSha256(checksum);
        variant.setTargetMaxSizeKb(req.targetMaxSizeKb());
        variant.setCompressionApplied(compressionApplied);
        variant.setReadabilityVerified(readable);
        variant.setProcessingStatus("TAILORED_READY");
        variant.setProcessingNotes("JD-tailored custom resume (" + rendererUsed + ", "
                + Math.max(1, pdfBytes.length / 1024) + " KB, original untouched).");
        DocumentVariant savedVariant = variantRepository.save(variant);

        Document standaloneDoc = null;
        if (req.saveAlsoInVault()) {
            String docKey = storageService.store("documents", "pdf", pdfBytes);
            Document copy = new Document();
            copy.setUserId(userId);
            copy.setOriginalFilename(desiredName);
            copy.setStorageKey(docKey);
            copy.setDocumentType(DocumentType.RESUME);
            copy.setContentType("application/pdf");
            copy.setSizeBytes(pdfBytes.length);
            copy.setChecksumSha256(checksum);
            copy.setVersionNumber(sourceDoc.getVersionNumber() + 1);
            copy.setParentDocumentId(sourceDoc.getId());
            copy.setNotes("JD-tailored custom resume built from " + sourceDoc.getOriginalFilename());
            standaloneDoc = documentRepository.save(copy);
        }

        auditService.record(userId, userEmail, "CUSTOM_RESUME_GENERATED", "DocumentVariant", savedVariant.getId(), "SUCCESS",
                "Source=" + sourceDoc.getId() + ", generated=" + savedVariant.getGeneratedFilename() + ", renderer=" + rendererUsed);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("variant", savedVariant);
        res.put("standaloneDocument", standaloneDoc);
        res.put("renderer", rendererUsed);
        res.put("downloadPath", "/api/documents/variants/" + savedVariant.getId() + "/download");
        return res;
    }

    /**
     * Strip any script tags, iframes, objects, or inline JS handlers while keeping clean resume HTML/CSS intact.
     */
    private String sanitizeResumeHtml(String raw) {
        if (raw == null) return "";
        return raw
                .replaceAll("(?is)<script[^>]*>.*?</script>", "")
                .replaceAll("(?is)<iframe[^>]*>.*?</iframe>", "")
                .replaceAll("(?is)<object[^>]*>.*?</object>", "")
                .replaceAll("(?is)<embed[^>]*>", "")
                .replaceAll("(?i)\\son[a-z]+\\s*=\\s*\"[^\"]*\"", "")
                .replaceAll("(?i)\\son[a-z]+\\s*=\\s*'[^']*'", "")
                .replaceAll("(?i)javascript:", "")
                .trim();
    }

    /**
     * Pure-Java fallback A4 PDF generator when Playwright worker is temporarily stopped.
     */
    private byte[] renderHtmlFallbackWithPdfBox(String html) {
        String plain = html
                .replaceAll("(?is)<style[^>]*>.*?</style>", "")
                .replaceAll("(?is)<head[^>]*>.*?</head>", "")
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</(p|div|h1|h2|h3|h4|li|tr|section|header)>", "\n")
                .replaceAll("(?i)<li[^>]*>", "- ")
                .replaceAll("<[^>]+>", " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("\u2022", "-")
                .replace("\u2013", "-")
                .replace("\u2014", "-")
                .replace("\u2019", "'")
                .replace("\u2018", "'")
                .replace("\u201c", "\"")
                .replace("\u201d", "\"");

        // Keep safe WinAnsi printable characters only
        String safeText = plain.replaceAll("[^\\x20-\\x7E\\n]", " ");
        List<String> wrappedLines = new ArrayList<>();
        for (String rawLine : safeText.split("\\r?\\n")) {
            String trimmed = rawLine.replaceAll("\\s+", " ").trim();
            if (trimmed.isBlank()) {
                if (!wrappedLines.isEmpty() && !wrappedLines.get(wrappedLines.size() - 1).isBlank()) {
                    wrappedLines.add("");
                }
                continue;
            }
            while (trimmed.length() > 92) {
                int cut = trimmed.lastIndexOf(' ', 92);
                if (cut < 30) cut = 92;
                wrappedLines.add(trimmed.substring(0, cut).trim());
                trimmed = trimmed.substring(cut).trim();
            }
            if (!trimmed.isBlank()) wrappedLines.add(trimmed);
        }

        try (PDDocument doc = new PDDocument()) {
            PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);

            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDPageContentStream cs = new PDPageContentStream(doc, page);
            float margin = 45f;
            float y = page.getMediaBox().getHeight() - margin;
            boolean firstLine = true;

            for (String line : wrappedLines) {
                if (y < margin + 14f) {
                    cs.close();
                    page = new PDPage(PDRectangle.A4);
                    doc.addPage(page);
                    cs = new PDPageContentStream(doc, page);
                    y = page.getMediaBox().getHeight() - margin;
                }
                if (line.isBlank()) {
                    y -= 7f;
                    continue;
                }
                boolean isHeading = firstLine || (line.length() <= 40 && line.equals(line.toUpperCase(Locale.ROOT)));
                float fontSize = firstLine ? 16f : (isHeading ? 11.5f : 9.8f);
                cs.beginText();
                cs.setFont(isHeading ? bold : regular, fontSize);
                cs.newLineAtOffset(margin, y);
                cs.showText(line);
                cs.endText();
                y -= (firstLine ? 20f : (isHeading ? 16f : 13.5f));
                firstLine = false;
            }
            cs.close();

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw ApiException.badRequest("Failed to generate PDF resume: " + e.getMessage());
        }
    }

    private List<String> toStringList(JsonNode arr) {
        List<String> list = new ArrayList<>();
        if (arr != null && arr.isArray()) {
            arr.forEach(n -> {
                String v = n.asText("").trim();
                if (!v.isBlank()) list.add(v);
            });
        }
        return list;
    }

    private String buildDefaultFilename(String fullName, String companyName, String jobTitle) {
        String base = (fullName != null && !fullName.isBlank() ? fullName : "Candidate")
                + (companyName != null && !companyName.isBlank() ? "_" + companyName : "")
                + (jobTitle != null && !jobTitle.isBlank() ? "_" + jobTitle : "");
        return base.replaceAll("[^a-zA-Z0-9]+", "_").replaceAll("_+", "_").replaceAll("^_|_$", "") + ".pdf";
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return "";
    }

    public record GenerateTailoredResumeRequest(
            @NotBlank String resumeDocumentId,
            String profileId,
            String jobId,
            String companyName,
            String jobTitle,
            String skillsRequired,
            String jobDescription,
            String customInstructions,
            Boolean includePortfolio,
            List<String> projectIds,
            List<String> selectedSkills
    ) {}

    public record SaveTailoredResumeRequest(
            @NotBlank String sourceDocumentId,
            @NotBlank String resumeHtml,
            String desiredFilename,
            Integer targetMaxSizeKb,
            boolean compress,
            String applicationId,
            boolean saveAlsoInVault
    ) {}
}
