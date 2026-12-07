-- V2: Move LinkedIn, GitHub, optional Portfolio, Role Email, Sender Preference, CTC/Notice/Total Exp,
-- and Role-Specific Experience records onto professional_profiles (SRS Section 14 Profile Inheritance).

ALTER TABLE professional_profiles ADD COLUMN contact_email VARCHAR(255);
ALTER TABLE professional_profiles ADD COLUMN preferred_sender_email_account_id VARCHAR(36);
ALTER TABLE professional_profiles ADD COLUMN linkedin_url VARCHAR(500);
ALTER TABLE professional_profiles ADD COLUMN github_url VARCHAR(500);
ALTER TABLE professional_profiles ADD COLUMN portfolio_url VARCHAR(500);
ALTER TABLE professional_profiles ADD COLUMN current_ctc VARCHAR(100);
ALTER TABLE professional_profiles ADD COLUMN notice_period VARCHAR(100);
ALTER TABLE professional_profiles ADD COLUMN total_experience_months INTEGER;

CREATE TABLE profile_experiences (
    id VARCHAR(36) PRIMARY KEY,
    profile_id VARCHAR(36) NOT NULL REFERENCES professional_profiles(id) ON DELETE CASCADE,
    record_type VARCHAR(32) NOT NULL DEFAULT 'EMPLOYMENT',
    organization VARCHAR(255) NOT NULL,
    designation_or_role VARCHAR(200) NOT NULL,
    location VARCHAR(150),
    start_date DATE,
    end_date DATE,
    currently_working BOOLEAN NOT NULL DEFAULT FALSE,
    responsibilities TEXT,
    technologies VARCHAR(1000),
    project_url VARCHAR(500)
);
CREATE INDEX idx_profile_experiences_profile ON profile_experiences(profile_id);
