package com.jarvis.application;

import com.jarvis.common.ApiException;
import com.jarvis.document.Document;
import com.jarvis.document.DocumentService;
import com.jarvis.document.DocumentVariant;
import com.jarvis.job.Job;
import com.jarvis.job.JobRepository;
import com.jarvis.profile.ProfessionalProfile;
import com.jarvis.profile.ProfessionalProfileService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Service
public class ApplicationService {

    private final ApplicationRepository applicationRepository;
    private final ApplicationSubmissionRepository submissionRepository;
    private final ApplicationDocumentRepository appDocumentRepository;
    private final ApplicationReplyRepository replyRepository;
    private final ProfessionalProfileService profileService;
    private final DocumentService documentService;
    private final JobRepository jobRepository;

    public ApplicationService(
            ApplicationRepository applicationRepository,
            ApplicationSubmissionRepository submissionRepository,
            ApplicationDocumentRepository appDocumentRepository,
            ApplicationReplyRepository replyRepository,
            ProfessionalProfileService profileService,
            DocumentService documentService,
            JobRepository jobRepository) {
        this.applicationRepository = applicationRepository;
        this.submissionRepository = submissionRepository;
        this.appDocumentRepository = appDocumentRepository;
        this.replyRepository = replyRepository;
        this.profileService = profileService;
        this.documentService = documentService;
        this.jobRepository = jobRepository;
    }

    /**
     * FR-077: Filter application history by date, company, title, profile, method, and status.
     */
    public List<Application> listApplications(
            String userId,
            String company,
            String jobTitle,
            String profileId,
            ApplicationMethod method,
            ApplicationStatus status,
            LocalDate fromDate,
            LocalDate toDate) {
        List<Application> all = applicationRepository.findByUserIdOrderByCreatedAtDesc(userId);
        return all.stream().filter(a -> {
            if (company != null && !company.isBlank()
                    && (a.getCompanyName() == null || !a.getCompanyName().toLowerCase().contains(company.trim().toLowerCase()))) {
                return false;
            }
            if (jobTitle != null && !jobTitle.isBlank()
                    && (a.getJobTitle() == null || !a.getJobTitle().toLowerCase().contains(jobTitle.trim().toLowerCase()))) {
                return false;
            }
            if (profileId != null && !profileId.isBlank() && !profileId.equals(a.getProfileId())) {
                return false;
            }
            if (method != null && a.getApplicationMethod() != method) {
                return false;
            }
            if (status != null && a.getStatus() != status) {
                return false;
            }
            Instant refTime = a.getAppliedAt() != null ? a.getAppliedAt() : a.getCreatedAt();
            LocalDate refDate = refTime.atZone(ZoneOffset.UTC).toLocalDate();
            if (fromDate != null && refDate.isBefore(fromDate)) {
                return false;
            }
            if (toDate != null && refDate.isAfter(toDate)) {
                return false;
            }
            return true;
        }).toList();
    }

    public Map<String, Object> getApplicationDetail(String userId, String applicationId) {
        Application app = getOwned(userId, applicationId);
        List<ApplicationSubmission> submissions = submissionRepository.findByApplicationIdAndUserIdOrderByAttemptedAtDesc(applicationId, userId);
        List<ApplicationDocument> docs = appDocumentRepository.findByApplicationIdAndUserIdOrderByCreatedAtDesc(applicationId, userId);
        List<ApplicationReply> replies = replyRepository.findByApplicationIdAndUserIdOrderByReceivedAtDesc(applicationId, userId);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("application", app);
        res.put("submissions", submissions);
        res.put("documents", docs);
        res.put("replies", replies);
        return res;
    }

    public Application getOwned(String userId, String applicationId) {
        return applicationRepository.findByIdAndUserId(applicationId, userId)
                .orElseThrow(() -> ApiException.notFound("Application record not found"));
    }

    /**
     * FR-068..FR-076: Manual or OTHER channel application record creation.
     */
    @Transactional
    public Application createManualApplication(String userId, String userEmail, CreateManualApplicationRequest req) {
        ProfessionalProfile profile = profileService.getProfile(userId, req.profileId());
        Document resume = documentService.getUserDocument(userId, req.resumeDocumentId());
        DocumentVariant variant = null;
        if (req.variantDocumentId() != null && !req.variantDocumentId().isBlank()) {
            variant = documentService.getUserVariant(userId, req.variantDocumentId());
        }

        Job job = null;
        if (req.jobId() != null && !req.jobId().isBlank()) {
            job = jobRepository.findByIdAndUserId(req.jobId(), userId).orElse(null);
        }

        Application app = new Application();
        app.setUserId(userId);
        app.setJobId(job != null ? job.getId() : null);
        app.setProfileId(profile.getId());
        app.setProfileNameSnapshot(profile.getProfileName());
        app.setResumeDocumentId(resume.getId());
        app.setSubmittedDocumentVariantId(variant != null ? variant.getId() : null);
        app.setSubmittedFilename(variant != null ? variant.getGeneratedFilename() : resume.getOriginalFilename());
        app.setCompanyName(req.companyName());
        app.setJobTitle(req.jobTitle());
        app.setJobDescriptionSnapshot(req.jobDescription() != null ? req.jobDescription() : (job != null ? job.getJobDescription() : null));
        app.setSourceType(req.sourceType() != null ? req.sourceType() : (job != null ? job.getSourceType().name() : "MANUAL"));
        app.setSourceUrl(req.sourceUrl() != null ? req.sourceUrl() : (job != null ? job.getSourceUrl() : null));
        app.setCareerUrl(req.careerUrl() != null ? req.careerUrl() : (job != null ? job.getApplicationUrl() : null));
        app.setHrName(req.hrName() != null ? req.hrName() : (job != null ? job.getHrName() : null));
        app.setHrMobile(req.hrMobile() != null ? req.hrMobile() : (job != null ? job.getHrMobile() : null));
        app.setHrEmail(req.hrEmail() != null ? req.hrEmail() : (job != null ? job.getHrEmail() : null));
        app.setApplicationMethod(req.method() != null ? req.method() : ApplicationMethod.OTHER);
        app.setStatus(req.status() != null ? req.status() : ApplicationStatus.APPLIED);
        app.setChannelState(app.getStatus() == ApplicationStatus.APPLIED || app.getStatus() == ApplicationStatus.SUBMITTED
                ? ChannelState.CONFIRMED_APPLICATION : ChannelState.DRAFT_PREPARED);
        app.setConfirmationReference(req.confirmationReference());
        app.setNotes(req.notes());
        app.setFollowUpAt(req.followUpAt());
        if (app.getStatus() == ApplicationStatus.APPLIED || app.getStatus() == ApplicationStatus.SUBMITTED) {
            app.setAppliedAt(Instant.now());
        }
        app = applicationRepository.save(app);
        recordSubmittedDocument(app, resume, variant);
        return app;
    }

    @Transactional
    public Application updateMetadata(String userId, String applicationId, UpdateApplicationRequest req) {
        Application app = getOwned(userId, applicationId);
        if (req.status() != null) {
            app.setStatus(req.status());
            if ((req.status() == ApplicationStatus.SUBMITTED || req.status() == ApplicationStatus.APPLIED) && app.getAppliedAt() == null) {
                app.setAppliedAt(Instant.now());
            }
        }
        if (req.notes() != null) app.setNotes(req.notes());
        if (req.followUpAt() != null) app.setFollowUpAt(req.followUpAt());
        if (req.confirmationReference() != null) app.setConfirmationReference(req.confirmationReference());
        if (req.hrName() != null) app.setHrName(req.hrName());
        if (req.hrMobile() != null) app.setHrMobile(req.hrMobile());
        if (req.hrEmail() != null) app.setHrEmail(req.hrEmail());
        if (req.careerUrl() != null) app.setCareerUrl(req.careerUrl());
        app.setUpdatedAt(Instant.now());
        return applicationRepository.save(app);
    }

    @Transactional
    public void deleteApplication(String userId, String applicationId) {
        Application app = getOwned(userId, applicationId);
        applicationRepository.delete(app);
    }

    public ApplicationDocument recordSubmittedDocument(Application app, Document sourceDoc, DocumentVariant variant) {
        ApplicationDocument ad = new ApplicationDocument();
        ad.setApplicationId(app.getId());
        ad.setUserId(app.getUserId());
        ad.setSourceDocumentId(sourceDoc.getId());
        ad.setVariantDocumentId(variant != null ? variant.getId() : null);
        ad.setOriginalFilename(sourceDoc.getOriginalFilename());
        ad.setSubmittedFilename(variant != null ? variant.getGeneratedFilename() : sourceDoc.getOriginalFilename());
        ad.setSubmittedSizeBytes(variant != null ? variant.getSizeBytes() : sourceDoc.getSizeBytes());
        ad.setChecksumSha256(variant != null ? variant.getChecksumSha256() : sourceDoc.getChecksumSha256());
        return appDocumentRepository.save(ad);
    }

    public Map<String, Object> getDashboardSummary(String userId) {
        List<Application> apps = applicationRepository.findByUserIdOrderByCreatedAtDesc(userId);
        Map<String, Long> byStatus = new LinkedHashMap<>();
        Map<String, Long> byMethod = new LinkedHashMap<>();
        long pendingReview = 0;
        for (Application a : apps) {
            byStatus.merge(a.getStatus().name(), 1L, Long::sum);
            byMethod.merge(a.getApplicationMethod().name(), 1L, Long::sum);
            if (a.getStatus() == ApplicationStatus.DRAFT || a.getStatus() == ApplicationStatus.READY_FOR_REVIEW) {
                pendingReview++;
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalApplications", apps.size());
        out.put("pendingApprovals", pendingReview);
        out.put("byStatus", byStatus);
        out.put("byMethod", byMethod);
        out.put("recentApplications", apps.stream().limit(8).toList());
        return out;
    }

    public record CreateManualApplicationRequest(
            String jobId,
            @jakarta.validation.constraints.NotBlank String profileId,
            @jakarta.validation.constraints.NotBlank String resumeDocumentId,
            String variantDocumentId,
            @jakarta.validation.constraints.NotBlank String companyName,
            @jakarta.validation.constraints.NotBlank String jobTitle,
            String jobDescription,
            String sourceType,
            String sourceUrl,
            String careerUrl,
            String hrName,
            String hrMobile,
            String hrEmail,
            ApplicationMethod method,
            ApplicationStatus status,
            String confirmationReference,
            String notes,
            LocalDate followUpAt
    ) {}

    public record UpdateApplicationRequest(
            ApplicationStatus status,
            String notes,
            LocalDate followUpAt,
            String confirmationReference,
            String hrName,
            String hrMobile,
            String hrEmail,
            String careerUrl
    ) {}
}
