-- V6: External Primary Inbox Company Email Alerts & Checked Inbox Message Deduplication

ALTER TABLE user_notifications ADD COLUMN external_message_id VARCHAR(500);
ALTER TABLE user_notifications ADD COLUMN sender_email VARCHAR(320);
ALTER TABLE user_notifications ADD COLUMN company_name VARCHAR(255);
ALTER TABLE user_notifications ADD COLUMN action_items TEXT;
ALTER TABLE user_notifications ADD COLUMN full_snippet TEXT;

CREATE INDEX idx_user_notifications_ext_msg ON user_notifications(user_id, external_message_id);

CREATE TABLE checked_inbox_messages (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    message_id VARCHAR(500) NOT NULL,
    outcome VARCHAR(40) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_checked_inbox_user_msg UNIQUE (user_id, message_id)
);
CREATE INDEX idx_checked_inbox_user ON checked_inbox_messages(user_id, created_at DESC);
