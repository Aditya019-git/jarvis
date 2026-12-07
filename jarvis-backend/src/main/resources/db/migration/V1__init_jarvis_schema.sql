-- Jarvis AI Job Apply Agent - Initial Schema (PostgreSQL & H2 PostgreSQL-mode compatible)

CREATE TABLE users (
    id VARCHAR(36) PRIMARY KEY,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(200) NOT NULL,
    mobile VARCHAR(40),
    role VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    last_active_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_users_role ON users(role);

CREATE TABLE user_sessions (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_id VARCHAR(64) NOT NULL UNIQUE,
    user_agent VARCHAR(500),
    ip_address VARCHAR(100),
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_user_sessions_user ON user_sessions(user_id);

CREATE TABLE password_reset_tokens (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL
);

CREATE TABLE member_invitations (
    id VARCHAR(36) PRIMARY KEY,
    email VARCHAR(255) NOT NULL,
    invite_code VARCHAR(64) NOT NULL UNIQUE,
    invited_by_user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    expires_at TIMESTAMP NOT NULL,
    accepted_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL
);

CREATE TABLE personal_details (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    full_name VARCHAR(200) NOT NULL,
    email VARCHAR(255) NOT NULL,
    mobile VARCHAR(40),
    alternate_phone VARCHAR(40),
    date_of_birth DATE,
    gender VARCHAR(40),
    current_city VARCHAR(120),
    preferred_locations VARCHAR(500),
    address TEXT,
    linkedin_url VARCHAR(500),
    github_url VARCHAR(500),
    portfolio_url VARCHAR(500),
    current_ctc VARCHAR(100),
    expected_ctc VARCHAR(100),
    notice_period VARCHAR(100),
    total_experience_months INTEGER DEFAULT 0,
    nationality VARCHAR(100),
    custom_fields_json TEXT,
    updated_at TIMESTAMP NOT NULL
);

CREATE TABLE user_photos (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    original_filename VARCHAR(255) NOT NULL,
    original_storage_key VARCHAR(500) NOT NULL,
    original_content_type VARCHAR(100) NOT NULL,
    original_size_bytes BIGINT NOT NULL,
    original_width INTEGER,
    original_height INTEGER,
    optimized_storage_key VARCHAR(500),
    optimized_content_type VARCHAR(100),
    optimized_size_bytes BIGINT,
    optimized_width INTEGER,
    optimized_height INTEGER,
    checksum_sha256 VARCHAR(64) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_user_photos_user ON user_photos(user_id);

CREATE TABLE education_records (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    qualification VARCHAR(150) NOT NULL,
    institution VARCHAR(255) NOT NULL,
    board_or_university VARCHAR(255),
    field_of_study VARCHAR(200),
    start_year INTEGER,
    passing_year INTEGER,
    grade_type VARCHAR(32) NOT NULL DEFAULT 'PERCENTAGE',
    marks_value VARCHAR(64) NOT NULL,
    location VARCHAR(150),
    achievements TEXT,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_education_user ON education_records(user_id);

CREATE TABLE experience_records (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    record_type VARCHAR(32) NOT NULL,
    organization VARCHAR(255) NOT NULL,
    designation_or_role VARCHAR(200) NOT NULL,
    location VARCHAR(150),
    start_date DATE,
    end_date DATE,
    currently_working BOOLEAN NOT NULL DEFAULT FALSE,
    responsibilities TEXT,
    technologies VARCHAR(1000),
    project_url VARCHAR(500),
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_experience_user ON experience_records(user_id);

CREATE TABLE professional_profiles (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    profile_name VARCHAR(200) NOT NULL,
    role_type VARCHAR(200) NOT NULL,
    experience_category VARCHAR(32) NOT NULL,
    headline VARCHAR(300),
    summary TEXT,
    responsibilities TEXT,
    certifications TEXT,
    preferred_locations VARCHAR(500),
    expected_salary VARCHAR(100),
    work_mode_preference VARCHAR(64),
    status VARCHAR(32) NOT NULL DEFAULT 'ACTIVE',
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_profiles_user ON professional_profiles(user_id);

CREATE TABLE profile_skills (
    id VARCHAR(36) PRIMARY KEY,
    profile_id VARCHAR(36) NOT NULL REFERENCES professional_profiles(id) ON DELETE CASCADE,
    skill_name VARCHAR(120) NOT NULL,
    proficiency VARCHAR(50),
    years_of_experience DOUBLE PRECISION
);
CREATE INDEX idx_profile_skills_profile ON profile_skills(profile_id);

CREATE TABLE profile_projects (
    id VARCHAR(36) PRIMARY KEY,
    profile_id VARCHAR(36) NOT NULL REFERENCES professional_profiles(id) ON DELETE CASCADE,
    title VARCHAR(200) NOT NULL,
    role VARCHAR(150),
    description TEXT,
    technologies VARCHAR(500),
    project_url VARCHAR(500),
    highlights TEXT
);
CREATE INDEX idx_profile_projects_profile ON profile_projects(profile_id);

CREATE TABLE documents (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    original_filename VARCHAR(255) NOT NULL,
    storage_key VARCHAR(500) NOT NULL,
    document_type VARCHAR(40) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    size_bytes BIGINT NOT NULL,
    checksum_sha256 VARCHAR(64) NOT NULL,
    version_number INTEGER NOT NULL DEFAULT 1,
    parent_document_id VARCHAR(36),
    notes VARCHAR(500),
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_documents_user ON documents(user_id);

CREATE TABLE profile_documents (
    profile_id VARCHAR(36) NOT NULL REFERENCES professional_profiles(id) ON DELETE CASCADE,
    document_id VARCHAR(36) NOT NULL REFERENCES documents(id) ON DELETE CASCADE,
    PRIMARY KEY (profile_id, document_id)
);

CREATE TABLE jobs (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    source_type VARCHAR(40) NOT NULL,
    source_url VARCHAR(1000),
    raw_text TEXT,
    screenshot_storage_key VARCHAR(500),
    company_name VARCHAR(255),
    job_title VARCHAR(255),
    location VARCHAR(255),
    work_mode VARCHAR(64),
    skills_required TEXT,
    experience_required VARCHAR(200),
    salary_range VARCHAR(150),
    job_description TEXT,
    hr_name VARCHAR(200),
    hr_mobile VARCHAR(60),
    hr_email VARCHAR(255),
    application_url VARCHAR(1000),
    ai_extracted BOOLEAN NOT NULL DEFAULT FALSE,
    extraction_provider VARCHAR(64),
    extraction_warnings TEXT,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_jobs_user ON jobs(user_id);

CREATE TABLE connected_email_accounts (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    provider VARCHAR(32) NOT NULL,
    email_address VARCHAR(255) NOT NULL,
    display_name VARCHAR(200),
    encrypted_access_token TEXT,
    encrypted_refresh_token TEXT,
    token_expires_at TIMESTAMP,
    smtp_host VARCHAR(255),
    smtp_port INTEGER,
    smtp_username VARCHAR(255),
    encrypted_smtp_password TEXT,
    scopes VARCHAR(500),
    status VARCHAR(32) NOT NULL DEFAULT 'CONNECTED',
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_email_accounts_user ON connected_email_accounts(user_id);

CREATE TABLE applications (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    job_id VARCHAR(36) REFERENCES jobs(id) ON DELETE SET NULL,
    profile_id VARCHAR(36) REFERENCES professional_profiles(id) ON DELETE SET NULL,
    profile_name_snapshot VARCHAR(200),
    resume_document_id VARCHAR(36) REFERENCES documents(id) ON DELETE SET NULL,
    submitted_document_variant_id VARCHAR(36),
    submitted_filename VARCHAR(255),
    company_name VARCHAR(255) NOT NULL,
    job_title VARCHAR(255) NOT NULL,
    job_description_snapshot TEXT,
    source_type VARCHAR(40),
    source_url VARCHAR(1000),
    career_url VARCHAR(1000),
    hr_name VARCHAR(200),
    hr_mobile VARCHAR(60),
    hr_email VARCHAR(255),
    application_method VARCHAR(40) NOT NULL,
    sender_email_account_id VARCHAR(36) REFERENCES connected_email_accounts(id) ON DELETE SET NULL,
    sender_email_snapshot VARCHAR(255),
    status VARCHAR(40) NOT NULL DEFAULT 'DRAFT',
    channel_state VARCHAR(60) NOT NULL DEFAULT 'DRAFT_PREPARED',
    draft_subject VARCHAR(500),
    draft_message TEXT,
    whatsapp_handoff_url TEXT,
    confirmation_reference VARCHAR(255),
    notes TEXT,
    follow_up_at DATE,
    applied_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_applications_user ON applications(user_id);
CREATE INDEX idx_applications_status ON applications(user_id, status);
CREATE INDEX idx_applications_method ON applications(user_id, application_method);

CREATE TABLE document_variants (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    source_document_id VARCHAR(36) NOT NULL REFERENCES documents(id) ON DELETE CASCADE,
    application_id VARCHAR(36) REFERENCES applications(id) ON DELETE SET NULL,
    generated_filename VARCHAR(255) NOT NULL,
    storage_key VARCHAR(500) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    size_bytes BIGINT NOT NULL,
    checksum_sha256 VARCHAR(64) NOT NULL,
    target_max_size_kb INTEGER,
    compression_applied BOOLEAN NOT NULL DEFAULT FALSE,
    readability_verified BOOLEAN NOT NULL DEFAULT TRUE,
    processing_status VARCHAR(32) NOT NULL DEFAULT 'READY',
    processing_notes VARCHAR(500),
    created_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_doc_variants_user ON document_variants(user_id);
CREATE INDEX idx_doc_variants_source ON document_variants(source_document_id);

CREATE TABLE application_submissions (
    id VARCHAR(36) PRIMARY KEY,
    application_id VARCHAR(36) NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    channel VARCHAR(40) NOT NULL,
    recipient VARCHAR(500),
    sender_account VARCHAR(255),
    subject VARCHAR(500),
    message_body TEXT,
    result_status VARCHAR(40) NOT NULL,
    confirmation_reference VARCHAR(255),
    error_message TEXT,
    attempted_at TIMESTAMP NOT NULL,
    confirmed_at TIMESTAMP
);
CREATE INDEX idx_app_submissions_app ON application_submissions(application_id);

CREATE TABLE application_documents (
    id VARCHAR(36) PRIMARY KEY,
    application_id VARCHAR(36) NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    source_document_id VARCHAR(36) NOT NULL REFERENCES documents(id) ON DELETE CASCADE,
    variant_document_id VARCHAR(36) REFERENCES document_variants(id) ON DELETE SET NULL,
    original_filename VARCHAR(255) NOT NULL,
    submitted_filename VARCHAR(255) NOT NULL,
    submitted_size_bytes BIGINT NOT NULL,
    checksum_sha256 VARCHAR(64) NOT NULL,
    created_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_app_documents_app ON application_documents(application_id);

CREATE TABLE browser_automation_sessions (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    application_id VARCHAR(36) REFERENCES applications(id) ON DELETE SET NULL,
    profile_id VARCHAR(36) REFERENCES professional_profiles(id) ON DELETE SET NULL,
    resume_document_id VARCHAR(36) REFERENCES documents(id) ON DELETE SET NULL,
    submitted_variant_id VARCHAR(36) REFERENCES document_variants(id) ON DELETE SET NULL,
    worker_session_id VARCHAR(100),
    target_url VARCHAR(1000) NOT NULL,
    site_type VARCHAR(40) NOT NULL DEFAULT 'CAREER_WEBSITE',
    status VARCHAR(50) NOT NULL,
    blocker_type VARCHAR(64),
    blocker_message TEXT,
    detected_fields_json TEXT,
    proposed_mappings_json TEXT,
    approved_mappings_json TEXT,
    inspect_screenshot_key VARCHAR(500),
    preview_screenshot_key VARCHAR(500),
    submitted_screenshot_key VARCHAR(500),
    confirmation_reference VARCHAR(255),
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_browser_sessions_user ON browser_automation_sessions(user_id);

CREATE TABLE system_governance_config (
    id VARCHAR(36) PRIMARY KEY,
    default_gemini_model VARCHAR(100) NOT NULL DEFAULT 'gemini-2.5-flash',
    daily_shared_budget_usd NUMERIC(12, 4) NOT NULL DEFAULT 10.0000,
    monthly_shared_budget_usd NUMERIC(12, 4) NOT NULL DEFAULT 100.0000,
    owner_reserved_budget_percent INTEGER NOT NULL DEFAULT 30,
    owner_inactivity_timeout_minutes INTEGER NOT NULL DEFAULT 5,
    provider_rpm_limit INTEGER NOT NULL DEFAULT 30,
    max_concurrent_ai_calls INTEGER NOT NULL DEFAULT 4,
    member_ai_globally_paused BOOLEAN NOT NULL DEFAULT FALSE,
    default_member_daily_requests INTEGER NOT NULL DEFAULT 50,
    default_member_monthly_requests INTEGER NOT NULL DEFAULT 500,
    default_member_daily_tokens BIGINT NOT NULL DEFAULT 250000,
    default_member_monthly_tokens BIGINT NOT NULL DEFAULT 3000000,
    default_member_daily_cost_usd NUMERIC(12, 4) NOT NULL DEFAULT 2.0000,
    default_member_monthly_cost_usd NUMERIC(12, 4) NOT NULL DEFAULT 20.0000,
    retention_days_originals INTEGER NOT NULL DEFAULT 365,
    retention_days_variants INTEGER NOT NULL DEFAULT 180,
    retention_days_applications INTEGER NOT NULL DEFAULT 730,
    updated_at TIMESTAMP NOT NULL
);

CREATE TABLE user_quotas (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    daily_request_limit INTEGER NOT NULL DEFAULT 50,
    monthly_request_limit INTEGER NOT NULL DEFAULT 500,
    daily_token_limit BIGINT NOT NULL DEFAULT 250000,
    monthly_token_limit BIGINT NOT NULL DEFAULT 3000000,
    daily_cost_limit_usd NUMERIC(12, 4) NOT NULL DEFAULT 2.0000,
    monthly_cost_limit_usd NUMERIC(12, 4) NOT NULL DEFAULT 20.0000,
    ai_access_paused BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMP NOT NULL
);

CREATE TABLE ai_request_queue (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    user_role VARCHAR(32) NOT NULL,
    task_type VARCHAR(64) NOT NULL,
    priority_score INTEGER NOT NULL,
    status VARCHAR(40) NOT NULL,
    reason TEXT,
    queued_at TIMESTAMP NOT NULL,
    started_at TIMESTAMP,
    completed_at TIMESTAMP
);
CREATE INDEX idx_ai_queue_status ON ai_request_queue(status, priority_score DESC);
CREATE INDEX idx_ai_queue_user ON ai_request_queue(user_id);

CREATE TABLE ai_usage_logs (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    request_id VARCHAR(36),
    model_name VARCHAR(100) NOT NULL,
    task_type VARCHAR(64) NOT NULL,
    prompt_tokens INTEGER NOT NULL DEFAULT 0,
    completion_tokens INTEGER NOT NULL DEFAULT 0,
    total_tokens INTEGER NOT NULL DEFAULT 0,
    estimated_cost_usd NUMERIC(12, 6) NOT NULL DEFAULT 0.000000,
    cached BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(40) NOT NULL,
    latency_ms BIGINT NOT NULL DEFAULT 0,
    error_message TEXT,
    created_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_ai_usage_user_time ON ai_usage_logs(user_id, created_at);
CREATE INDEX idx_ai_usage_time ON ai_usage_logs(created_at);

CREATE TABLE ai_cache_entries (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    cache_key_hash VARCHAR(64) NOT NULL,
    task_type VARCHAR(64) NOT NULL,
    model_name VARCHAR(100) NOT NULL,
    response_json TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    expires_at TIMESTAMP NOT NULL
);
CREATE UNIQUE INDEX idx_ai_cache_user_key ON ai_cache_entries(user_id, cache_key_hash);

CREATE TABLE audit_logs (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36),
    actor_email VARCHAR(255),
    action VARCHAR(100) NOT NULL,
    entity_type VARCHAR(80),
    entity_id VARCHAR(64),
    outcome VARCHAR(32) NOT NULL,
    details VARCHAR(1000),
    ip_address VARCHAR(100),
    created_at TIMESTAMP NOT NULL
);
CREATE INDEX idx_audit_logs_time ON audit_logs(created_at);
CREATE INDEX idx_audit_logs_user ON audit_logs(user_id);
