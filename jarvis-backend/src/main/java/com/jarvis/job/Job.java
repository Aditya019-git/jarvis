package com.jarvis.job;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "jobs")
public class Job {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", nullable = false, length = 40)
    private JobSourceType sourceType = JobSourceType.MANUAL;

    @Column(name = "source_url", length = 1000)
    private String sourceUrl;

    @Column(name = "raw_text", columnDefinition = "TEXT")
    private String rawText;

    @Column(name = "screenshot_storage_key", length = 500)
    private String screenshotStorageKey;

    @Column(name = "company_name")
    private String companyName;

    @Column(name = "job_title")
    private String jobTitle;

    @Column
    private String location;

    @Column(name = "work_mode", length = 64)
    private String workMode;

    @Column(name = "skills_required", columnDefinition = "TEXT")
    private String skillsRequired;

    @Column(name = "experience_required", length = 200)
    private String experienceRequired;

    @Column(name = "salary_range", length = 150)
    private String salaryRange;

    @Column(name = "job_description", columnDefinition = "TEXT")
    private String jobDescription;

    @Column(name = "hr_name", length = 200)
    private String hrName;

    @Column(name = "hr_mobile", length = 60)
    private String hrMobile;

    @Column(name = "hr_email")
    private String hrEmail;

    @Column(name = "application_url", length = 1000)
    private String applicationUrl;

    @Column(name = "ai_extracted", nullable = false)
    private boolean aiExtracted = false;

    @Column(name = "extraction_provider", length = 64)
    private String extractionProvider;

    @Column(name = "extraction_warnings", columnDefinition = "TEXT")
    private String extractionWarnings;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public JobSourceType getSourceType() { return sourceType; }
    public void setSourceType(JobSourceType sourceType) { this.sourceType = sourceType; }
    public String getSourceUrl() { return sourceUrl; }
    public void setSourceUrl(String sourceUrl) { this.sourceUrl = sourceUrl; }
    public String getRawText() { return rawText; }
    public void setRawText(String rawText) { this.rawText = rawText; }
    public String getScreenshotStorageKey() { return screenshotStorageKey; }
    public void setScreenshotStorageKey(String screenshotStorageKey) { this.screenshotStorageKey = screenshotStorageKey; }
    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }
    public String getJobTitle() { return jobTitle; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getWorkMode() { return workMode; }
    public void setWorkMode(String workMode) { this.workMode = workMode; }
    public String getSkillsRequired() { return skillsRequired; }
    public void setSkillsRequired(String skillsRequired) { this.skillsRequired = skillsRequired; }
    public String getExperienceRequired() { return experienceRequired; }
    public void setExperienceRequired(String experienceRequired) { this.experienceRequired = experienceRequired; }
    public String getSalaryRange() { return salaryRange; }
    public void setSalaryRange(String salaryRange) { this.salaryRange = salaryRange; }
    public String getJobDescription() { return jobDescription; }
    public void setJobDescription(String jobDescription) { this.jobDescription = jobDescription; }
    public String getHrName() { return hrName; }
    public void setHrName(String hrName) { this.hrName = hrName; }
    public String getHrMobile() { return hrMobile; }
    public void setHrMobile(String hrMobile) { this.hrMobile = hrMobile; }
    public String getHrEmail() { return hrEmail; }
    public void setHrEmail(String hrEmail) { this.hrEmail = hrEmail; }
    public String getApplicationUrl() { return applicationUrl; }
    public void setApplicationUrl(String applicationUrl) { this.applicationUrl = applicationUrl; }
    public boolean isAiExtracted() { return aiExtracted; }
    public void setAiExtracted(boolean aiExtracted) { this.aiExtracted = aiExtracted; }
    public String getExtractionProvider() { return extractionProvider; }
    public void setExtractionProvider(String extractionProvider) { this.extractionProvider = extractionProvider; }
    public String getExtractionWarnings() { return extractionWarnings; }
    public void setExtractionWarnings(String extractionWarnings) { this.extractionWarnings = extractionWarnings; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
