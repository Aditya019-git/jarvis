package com.jarvis.profile;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "profile_experiences")
public class ProfileExperience {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_id", nullable = false)
    private ProfessionalProfile profile;

    @Enumerated(EnumType.STRING)
    @Column(name = "record_type", nullable = false, length = 32)
    private ExperienceRecordType recordType = ExperienceRecordType.EMPLOYMENT;

    @Column(nullable = false, length = 255)
    private String organization;

    @Column(name = "designation_or_role", nullable = false, length = 200)
    private String designationOrRole;

    @Column(length = 150)
    private String location;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "currently_working", nullable = false)
    private boolean currentlyWorking = false;

    @Column(columnDefinition = "TEXT")
    private String responsibilities;

    @Column(length = 1000)
    private String technologies;

    @Column(name = "project_url", length = 500)
    private String projectUrl;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public ProfessionalProfile getProfile() { return profile; }
    public void setProfile(ProfessionalProfile profile) { this.profile = profile; }
    public ExperienceRecordType getRecordType() { return recordType; }
    public void setRecordType(ExperienceRecordType recordType) { this.recordType = recordType; }
    public String getOrganization() { return organization; }
    public void setOrganization(String organization) { this.organization = organization; }
    public String getDesignationOrRole() { return designationOrRole; }
    public void setDesignationOrRole(String designationOrRole) { this.designationOrRole = designationOrRole; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getEndDate() { return endDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public boolean isCurrentlyWorking() { return currentlyWorking; }
    public void setCurrentlyWorking(boolean currentlyWorking) { this.currentlyWorking = currentlyWorking; }
    public String getResponsibilities() { return responsibilities; }
    public void setResponsibilities(String responsibilities) { this.responsibilities = responsibilities; }
    public String getTechnologies() { return technologies; }
    public void setTechnologies(String technologies) { this.technologies = technologies; }
    public String getProjectUrl() { return projectUrl; }
    public void setProjectUrl(String projectUrl) { this.projectUrl = projectUrl; }
}
