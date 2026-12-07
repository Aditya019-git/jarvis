package com.jarvis.profile;

import jakarta.persistence.*;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "professional_profiles")
public class ProfessionalProfile {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "profile_name", nullable = false, length = 200)
    private String profileName;

    @Column(name = "role_type", nullable = false, length = 200)
    private String roleType;

    @Enumerated(EnumType.STRING)
    @Column(name = "experience_category", nullable = false, length = 32)
    private ExperienceCategory experienceCategory = ExperienceCategory.FRESHER;

    @Column(length = 300)
    private String headline;

    @Column(columnDefinition = "TEXT")
    private String summary;

    @Column(columnDefinition = "TEXT")
    private String responsibilities;

    @Column(columnDefinition = "TEXT")
    private String certifications;

    @Column(name = "preferred_locations", length = 500)
    private String preferredLocations;

    @Column(name = "expected_salary", length = 100)
    private String expectedSalary;

    @Column(name = "work_mode_preference", length = 64)
    private String workModePreference;

    @Column(name = "contact_email")
    private String contactEmail;

    @Column(name = "preferred_sender_email_account_id", length = 36)
    private String preferredSenderEmailAccountId;

    @Column(name = "linkedin_url", length = 500)
    private String linkedinUrl;

    @Column(name = "github_url", length = 500)
    private String githubUrl;

    @Column(name = "portfolio_url", length = 500)
    private String portfolioUrl;

    @Column(name = "current_ctc", length = 100)
    private String currentCtc;

    @Column(name = "notice_period", length = 100)
    private String noticePeriod;

    @Column(name = "total_experience_months")
    private Integer totalExperienceMonths;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ProfileStatus status = ProfileStatus.ACTIVE;

    @Column(name = "is_default", nullable = false)
    private boolean defaultProfile = false;

    @OneToMany(mappedBy = "profile", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    private List<ProfileSkill> skills = new ArrayList<>();

    @OneToMany(mappedBy = "profile", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    private List<ProfileProject> projects = new ArrayList<>();

    @OneToMany(mappedBy = "profile", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    private List<ProfileExperience> experiences = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @CollectionTable(name = "profile_documents", joinColumns = @JoinColumn(name = "profile_id"))
    @Column(name = "document_id", length = 36)
    private List<String> documentIds = new ArrayList<>();

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getProfileName() { return profileName; }
    public void setProfileName(String profileName) { this.profileName = profileName; }
    public String getRoleType() { return roleType; }
    public void setRoleType(String roleType) { this.roleType = roleType; }
    public ExperienceCategory getExperienceCategory() { return experienceCategory; }
    public void setExperienceCategory(ExperienceCategory experienceCategory) { this.experienceCategory = experienceCategory; }
    public String getHeadline() { return headline; }
    public void setHeadline(String headline) { this.headline = headline; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getResponsibilities() { return responsibilities; }
    public void setResponsibilities(String responsibilities) { this.responsibilities = responsibilities; }
    public String getCertifications() { return certifications; }
    public void setCertifications(String certifications) { this.certifications = certifications; }
    public String getPreferredLocations() { return preferredLocations; }
    public void setPreferredLocations(String preferredLocations) { this.preferredLocations = preferredLocations; }
    public String getExpectedSalary() { return expectedSalary; }
    public void setExpectedSalary(String expectedSalary) { this.expectedSalary = expectedSalary; }
    public String getWorkModePreference() { return workModePreference; }
    public void setWorkModePreference(String workModePreference) { this.workModePreference = workModePreference; }
    public String getContactEmail() { return contactEmail; }
    public void setContactEmail(String contactEmail) { this.contactEmail = contactEmail; }
    public String getPreferredSenderEmailAccountId() { return preferredSenderEmailAccountId; }
    public void setPreferredSenderEmailAccountId(String preferredSenderEmailAccountId) { this.preferredSenderEmailAccountId = preferredSenderEmailAccountId; }
    public String getLinkedinUrl() { return linkedinUrl; }
    public void setLinkedinUrl(String linkedinUrl) { this.linkedinUrl = linkedinUrl; }
    public String getGithubUrl() { return githubUrl; }
    public void setGithubUrl(String githubUrl) { this.githubUrl = githubUrl; }
    public String getPortfolioUrl() { return portfolioUrl; }
    public void setPortfolioUrl(String portfolioUrl) { this.portfolioUrl = portfolioUrl; }
    public String getCurrentCtc() { return currentCtc; }
    public void setCurrentCtc(String currentCtc) { this.currentCtc = currentCtc; }
    public String getNoticePeriod() { return noticePeriod; }
    public void setNoticePeriod(String noticePeriod) { this.noticePeriod = noticePeriod; }
    public Integer getTotalExperienceMonths() { return totalExperienceMonths; }
    public void setTotalExperienceMonths(Integer totalExperienceMonths) { this.totalExperienceMonths = totalExperienceMonths; }
    public ProfileStatus getStatus() { return status; }
    public void setStatus(ProfileStatus status) { this.status = status; }
    public boolean isDefaultProfile() { return defaultProfile; }
    public void setDefaultProfile(boolean defaultProfile) { this.defaultProfile = defaultProfile; }
    public List<ProfileSkill> getSkills() { return skills; }
    public void setSkills(List<ProfileSkill> skills) { this.skills = skills; }
    public List<ProfileProject> getProjects() { return projects; }
    public void setProjects(List<ProfileProject> projects) { this.projects = projects; }
    public List<ProfileExperience> getExperiences() { return experiences; }
    public void setExperiences(List<ProfileExperience> experiences) { this.experiences = experiences; }
    public List<String> getDocumentIds() { return documentIds; }
    public void setDocumentIds(List<String> documentIds) { this.documentIds = documentIds; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
