-- V7: Persistent Database Blob Storage
-- Ensures uploaded resumes, certificates, photos, job screenshots, and generated JD PDFs
-- survive ephemeral container restarts on cloud free tiers (e.g., Render Free + Neon PostgreSQL).

CREATE TABLE stored_file_blobs (
    storage_key VARCHAR(500) PRIMARY KEY,
    content BYTEA NOT NULL,
    size_bytes BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
