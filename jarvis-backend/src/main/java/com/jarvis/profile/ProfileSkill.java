package com.jarvis.profile;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "profile_skills")
public class ProfileSkill {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "profile_id", nullable = false)
    private ProfessionalProfile profile;

    @Column(name = "skill_name", nullable = false, length = 120)
    private String skillName;

    @Column(length = 50)
    private String proficiency;

    @Column(name = "years_of_experience")
    private Double yearsOfExperience;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public ProfessionalProfile getProfile() { return profile; }
    public void setProfile(ProfessionalProfile profile) { this.profile = profile; }
    public String getSkillName() { return skillName; }
    public void setSkillName(String skillName) { this.skillName = skillName; }
    public String getProficiency() { return proficiency; }
    public void setProficiency(String proficiency) { this.proficiency = proficiency; }
    public Double getYearsOfExperience() { return yearsOfExperience; }
    public void setYearsOfExperience(Double yearsOfExperience) { this.yearsOfExperience = yearsOfExperience; }
}
