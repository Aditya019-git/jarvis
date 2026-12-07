package com.jarvis.automation;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "browser_automation_sessions")
public class BrowserAutomationSession {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "application_id", length = 36)
    private String applicationId;

    @Column(name = "profile_id", length = 36)
    private String profileId;

    @Column(name = "resume_document_id", length = 36)
    private String resumeDocumentId;

    @Column(name = "submitted_variant_id", length = 36)
    private String submittedVariantId;

    @Column(name = "worker_session_id", length = 100)
    private String workerSessionId;

    @Column(name = "target_url", nullable = false, length = 1000)
    private String targetUrl;

    @Column(name = "site_type", nullable = false, length = 40)
    private String siteType = "CAREER_WEBSITE";

    @Column(nullable = false, length = 50)
    private String status = "INSPECTED";

    @Column(name = "blocker_type", length = 64)
    private String blockerType;

    @Column(name = "blocker_message", columnDefinition = "TEXT")
    private String blockerMessage;

    @Column(name = "detected_fields_json", columnDefinition = "TEXT")
    private String detectedFieldsJson;

    @Column(name = "proposed_mappings_json", columnDefinition = "TEXT")
    private String proposedMappingsJson;

    @Column(name = "approved_mappings_json", columnDefinition = "TEXT")
    private String approvedMappingsJson;

    @Column(name = "inspect_screenshot_key", length = 500)
    private String inspectScreenshotKey;

    @Column(name = "preview_screenshot_key", length = 500)
    private String previewScreenshotKey;

    @Column(name = "submitted_screenshot_key", length = 500)
    private String submittedScreenshotKey;

    @Column(name = "confirmation_reference")
    private String confirmationReference;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getApplicationId() { return applicationId; }
    public void setApplicationId(String applicationId) { this.applicationId = applicationId; }
    public String getProfileId() { return profileId; }
    public void setProfileId(String profileId) { this.profileId = profileId; }
    public String getResumeDocumentId() { return resumeDocumentId; }
    public void setResumeDocumentId(String resumeDocumentId) { this.resumeDocumentId = resumeDocumentId; }
    public String getSubmittedVariantId() { return submittedVariantId; }
    public void setSubmittedVariantId(String submittedVariantId) { this.submittedVariantId = submittedVariantId; }
    public String getWorkerSessionId() { return workerSessionId; }
    public void setWorkerSessionId(String workerSessionId) { this.workerSessionId = workerSessionId; }
    public String getTargetUrl() { return targetUrl; }
    public void setTargetUrl(String targetUrl) { this.targetUrl = targetUrl; }
    public String getSiteType() { return siteType; }
    public void setSiteType(String siteType) { this.siteType = siteType; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getBlockerType() { return blockerType; }
    public void setBlockerType(String blockerType) { this.blockerType = blockerType; }
    public String getBlockerMessage() { return blockerMessage; }
    public void setBlockerMessage(String blockerMessage) { this.blockerMessage = blockerMessage; }
    public String getDetectedFieldsJson() { return detectedFieldsJson; }
    public void setDetectedFieldsJson(String detectedFieldsJson) { this.detectedFieldsJson = detectedFieldsJson; }
    public String getProposedMappingsJson() { return proposedMappingsJson; }
    public void setProposedMappingsJson(String proposedMappingsJson) { this.proposedMappingsJson = proposedMappingsJson; }
    public String getApprovedMappingsJson() { return approvedMappingsJson; }
    public void setApprovedMappingsJson(String approvedMappingsJson) { this.approvedMappingsJson = approvedMappingsJson; }
    public String getInspectScreenshotKey() { return inspectScreenshotKey; }
    public void setInspectScreenshotKey(String inspectScreenshotKey) { this.inspectScreenshotKey = inspectScreenshotKey; }
    public String getPreviewScreenshotKey() { return previewScreenshotKey; }
    public void setPreviewScreenshotKey(String previewScreenshotKey) { this.previewScreenshotKey = previewScreenshotKey; }
    public String getSubmittedScreenshotKey() { return submittedScreenshotKey; }
    public void setSubmittedScreenshotKey(String submittedScreenshotKey) { this.submittedScreenshotKey = submittedScreenshotKey; }
    public String getConfirmationReference() { return confirmationReference; }
    public void setConfirmationReference(String confirmationReference) { this.confirmationReference = confirmationReference; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
