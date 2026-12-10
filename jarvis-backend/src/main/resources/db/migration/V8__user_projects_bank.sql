-- V8: Dedicated Master Projects Bank for the Resume Builder
-- Lets users store rich, detailed project information that Gemini AI condenses
-- into concise, JD-aligned resume bullet points during custom resume generation.

CREATE TABLE user_projects (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title VARCHAR(200) NOT NULL,
    role VARCHAR(150),
    duration VARCHAR(100),
    technologies VARCHAR(1000),
    github_url VARCHAR(500),
    live_url VARCHAR(500),
    detailed_description TEXT,
    highlights TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_user_projects_user ON user_projects(user_id, updated_at DESC);
