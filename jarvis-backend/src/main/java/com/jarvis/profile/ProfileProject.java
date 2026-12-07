package com.jarvis.profile;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "profile_projects")
public class ProfileProject {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_id", nullable = false)
    private ProfessionalProfile profile;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 150)
    private String role;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(length = 500)
    private String technologies;

    @Column(name = "project_url", length = 500)
    private String projectUrl;

    @Column(columnDefinition = "TEXT")
    private String highlights;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public ProfessionalProfile getProfile() { return profile; }
    public void setProfile(ProfessionalProfile profile) { this.profile = profile; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getTechnologies() { return technologies; }
    public void setTechnologies(String technologies) { this.technologies = technologies; }
    public String getProjectUrl() { return projectUrl; }
    public void setProjectUrl(String projectUrl) { this.projectUrl = projectUrl; }
    public String getHighlights() { return highlights; }
    public void setHighlights(String highlights) { this.highlights = highlights; }
}
