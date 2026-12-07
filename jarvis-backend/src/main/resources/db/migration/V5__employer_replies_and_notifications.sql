-- V5: Employer Email Reply Watcher, AI Reply Classification & User Notification Center

ALTER TABLE connected_email_accounts ADD COLUMN imap_host VARCHAR(255);
ALTER TABLE connected_email_accounts ADD COLUMN imap_port INTEGER NOT NULL DEFAULT 993;
ALTER TABLE connected_email_accounts ADD COLUMN reply_watch_enabled BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE connected_email_accounts ADD COLUMN last_inbox_sync_at TIMESTAMP;
ALTER TABLE connected_email_accounts ADD COLUMN last_inbox_sync_error TEXT;

ALTER TABLE applications ADD COLUMN has_unread_reply BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE applications ADD COLUMN latest_reply_summary VARCHAR(500);
ALTER TABLE applications ADD COLUMN last_reply_at TIMESTAMP;

CREATE TABLE application_replies (
    id VARCHAR(36) PRIMARY KEY,
    application_id VARCHAR(36) NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    email_account_id VARCHAR(36),
    message_id VARCHAR(500) NOT NULL,
    in_reply_to VARCHAR(500),
    from_email VARCHAR(320) NOT NULL,
    from_name VARCHAR(255),
    subject VARCHAR(500),
    body_snippet TEXT,
    full_body TEXT,
    classification VARCHAR(40) NOT NULL,
    ai_summary TEXT,
    suggested_status VARCHAR(40),
    action_items TEXT,
    received_at TIMESTAMP NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_app_replies_user_msg UNIQUE (user_id, message_id)
);
CREATE INDEX idx_app_replies_app ON application_replies(application_id, received_at DESC);
CREATE INDEX idx_app_replies_user_unread ON application_replies(user_id, is_read, received_at DESC);

CREATE TABLE user_notifications (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36) NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    application_id VARCHAR(36),
    reply_id VARCHAR(36),
    notification_type VARCHAR(40) NOT NULL,
    title VARCHAR(300) NOT NULL,
    message TEXT NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_user_notifications_user ON user_notifications(user_id, is_read, created_at DESC);
