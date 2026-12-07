package com.jarvis.application;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "applications")
public class Application {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "job_id", length = 36)
    private String jobId;

    @Column(name = "profile_id", length = 36)
    private String profileId;

    @Column(name = "profile_name_snapshot", length = 200)
    private String profileNameSnapshot;

    @Column(name = "resume_document_id", length = 36)
    private String resumeDocumentId;

    @Column(name = "submitted_document_variant_id", length = 36)
    private String submittedDocumentVariantId;

    @Column(name = "submitted_filename")
    private String submittedFilename;

    @Column(name = "additional_document_ids", columnDefinition = "TEXT")
    private String additionalDocumentIds;

    @Column(name = "company_name", nullable = false)
    private String companyName;

    @Column(name = "job_title", nullable = false)
    private String jobTitle;

    @Column(name = "job_description_snapshot", columnDefinition = "TEXT")
    private String jobDescriptionSnapshot;

    @Column(name = "source_type", length = 40)
    private String sourceType;

    @Column(name = "source_url", length = 1000)
    private String sourceUrl;

    @Column(name = "career_url", length = 1000)
    private String careerUrl;

    @Column(name = "hr_name", length = 200)
    private String hrName;

    @Column(name = "hr_mobile", length = 60)
    private String hrMobile;

    @Column(name = "hr_email")
    private String hrEmail;

    @Enumerated(EnumType.STRING)
    @Column(name = "application_method", nullable = false, length = 40)
    private ApplicationMethod applicationMethod;

    @Column(name = "sender_email_account_id", length = 36)
    private String senderEmailAccountId;

    @Column(name = "sender_email_snapshot")
    private String senderEmailSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ApplicationStatus status = ApplicationStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel_state", nullable = false, length = 60)
    private ChannelState channelState = ChannelState.DRAFT_PREPARED;

    @Column(name = "draft_subject", length = 500)
    private String draftSubject;

    @Column(name = "draft_message", columnDefinition = "TEXT")
    private String draftMessage;

    @Column(name = "whatsapp_handoff_url", columnDefinition = "TEXT")
    private String whatsappHandoffUrl;

    @Column(name = "confirmation_reference")
    private String confirmationReference;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Column(name = "follow_up_at")
    private LocalDate followUpAt;

    @Column(name = "applied_at")
    private Instant appliedAt;

    @Column(name = "has_unread_reply", nullable = false)
    private boolean hasUnreadReply = false;

    @Column(name = "latest_reply_summary", length = 500)
    private String latestReplySummary;

    @Column(name = "last_reply_at")
    private Instant lastReplyAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getJobId() { return jobId; }
    public void setJobId(String jobId) { this.jobId = jobId; }
    public String getProfileId() { return profileId; }
    public void setProfileId(String profileId) { this.profileId = profileId; }
    public String getProfileNameSnapshot() { return profileNameSnapshot; }
    public void setProfileNameSnapshot(String profileNameSnapshot) { this.profileNameSnapshot = profileNameSnapshot; }
    public String getResumeDocumentId() { return resumeDocumentId; }
    public void setResumeDocumentId(String resumeDocumentId) { this.resumeDocumentId = resumeDocumentId; }
    public String getSubmittedDocumentVariantId() { return submittedDocumentVariantId; }
    public void setSubmittedDocumentVariantId(String submittedDocumentVariantId) { this.submittedDocumentVariantId = submittedDocumentVariantId; }
    public String getSubmittedFilename() { return submittedFilename; }
    public void setSubmittedFilename(String submittedFilename) { this.submittedFilename = submittedFilename; }
    public String getAdditionalDocumentIds() { return additionalDocumentIds; }
    public void setAdditionalDocumentIds(String additionalDocumentIds) { this.additionalDocumentIds = additionalDocumentIds; }
    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }
    public String getJobTitle() { return jobTitle; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }
    public String getJobDescriptionSnapshot() { return jobDescriptionSnapshot; }
    public void setJobDescriptionSnapshot(String jobDescriptionSnapshot) { this.jobDescriptionSnapshot = jobDescriptionSnapshot; }
    public String getSourceType() { return sourceType; }
    public void setSourceType(String sourceType) { this.sourceType = sourceType; }
    public String getSourceUrl() { return sourceUrl; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }
    public String getCareerUrl() { return careerUrl; }
    public void setCareerUrl(String careerUrl) { this.careerUrl = careerUrl; }
    public String getHrName() { return hrName; }
    public void setHrName(String hrName) { this.hrName = hrName; }
    public String getHrMobile() { return hrMobile; }
    public void setHrMobile(String hrMobile) { this.hrMobile = hrMobile; }
    public String getHrEmail() { return hrEmail; }
    public void setHrEmail(String hrEmail) { this.hrEmail = hrEmail; }
    public ApplicationMethod getApplicationMethod() { return applicationMethod; }
    public void setApplicationMethod(ApplicationMethod applicationMethod) { this.applicationMethod = applicationMethod; }
    public String getSenderEmailAccountId() { return senderEmailAccountId; }
    public void setSenderEmailAccountId(String senderEmailAccountId) { this.senderEmailAccountId = senderEmailAccountId; }
    public String getSenderEmailSnapshot() { return senderEmailSnapshot; }
    public void setSenderEmailSnapshot(String senderEmailSnapshot) { this.senderEmailSnapshot = senderEmailSnapshot; }
    public ApplicationStatus getStatus() { return status; }
    public void setStatus(ApplicationStatus status) { this.status = status; }
    public ChannelState getChannelState() { return channelState; }
    public void setChannelState(ChannelState channelState) { this.channelState = channelState; }
    public String getDraftSubject() { return draftSubject; }
    public void setDraftSubject(String draftSubject) { this.draftSubject = draftSubject; }
    public String getDraftMessage() { return draftMessage; }
    public void setDraftMessage(String draftMessage) { this.draftMessage = draftMessage; }
    public String getWhatsappHandoffUrl() { return whatsappHandoffUrl; }
    public void setWhatsappHandoffUrl(String whatsappHandoffUrl) { this.whatsappHandoffUrl = whatsappHandoffUrl; }
    public String getConfirmationReference() { return confirmationReference; }
    public void setConfirmationReference(String confirmationReference) { this.confirmationReference = confirmationReference; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public LocalDate getFollowUpAt() { return followUpAt; }
    public void setFollowUpAt(LocalDate followUpAt) { this.followUpAt = followUpAt; }
    public Instant getAppliedAt() { return appliedAt; }
    public void setAppliedAt(Instant appliedAt) { this.appliedAt = appliedAt; }
    public boolean isHasUnreadReply() { return hasUnreadReply; }
    public void setHasUnreadReply(boolean hasUnreadReply) { this.hasUnreadReply = hasUnreadReply; }
    public String getLatestReplySummary() { return latestReplySummary; }
    public void setLatestReplySummary(String latestReplySummary) { this.latestReplySummary = latestReplySummary; }
    public Instant getLastReplyAt() { return lastReplyAt; }
    public void setLastReplyAt(Instant lastReplyAt) { this.lastReplyAt = lastReplyAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
