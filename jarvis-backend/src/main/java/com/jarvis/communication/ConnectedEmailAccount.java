package com.jarvis.communication;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "connected_email_accounts")
public class ConnectedEmailAccount {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private EmailProvider provider;

    @Column(name = "email_address", nullable = false)
    private String emailAddress;

    @Column(name = "display_name", length = 200)
    private String displayName;

    @JsonIgnore
    @Column(name = "encrypted_access_token", columnDefinition = "TEXT")
    private String encryptedAccessToken;

    @JsonIgnore
    @Column(name = "encrypted_refresh_token", columnDefinition = "TEXT")
    private String encryptedRefreshToken;

    @Column(name = "token_expires_at")
    private Instant tokenExpiresAt;

    @Column(name = "smtp_host")
    private String smtpHost;

    @Column(name = "smtp_port")
    private Integer smtpPort;

    @Column(name = "smtp_username")
    private String smtpUsername;

    @JsonIgnore
    @Column(name = "encrypted_smtp_password", columnDefinition = "TEXT")
    private String encryptedSmtpPassword;

    @Column(length = 500)
    private String scopes;

    @Column(nullable = false, length = 32)
    private String status = "CONNECTED";

    @Column(name = "imap_host")
    private String imapHost;

    @Column(name = "imap_port", nullable = false)
    private Integer imapPort = 993;

    @Column(name = "reply_watch_enabled", nullable = false)
    private boolean replyWatchEnabled = true;

    @Column(name = "last_inbox_sync_at")
    private Instant lastInboxSyncAt;

    @Column(name = "last_inbox_sync_error", columnDefinition = "TEXT")
    private String lastInboxSyncError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public EmailProvider getProvider() { return provider; }
    public void setProvider(EmailProvider provider) { this.provider = provider; }
    public String getEmailAddress() { return emailAddress; }
    public void setEmailAddress(String emailAddress) { this.emailAddress = emailAddress; }
    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public String getEncryptedAccessToken() { return encryptedAccessToken; }
    public void setEncryptedAccessToken(String encryptedAccessToken) { this.encryptedAccessToken = encryptedAccessToken; }
    public String getEncryptedRefreshToken() { return encryptedRefreshToken; }
    public void setEncryptedRefreshToken(String encryptedRefreshToken) { this.encryptedRefreshToken = encryptedRefreshToken; }
    public Instant getTokenExpiresAt() { return tokenExpiresAt; }
    public void setTokenExpiresAt(Instant tokenExpiresAt) { this.tokenExpiresAt = tokenExpiresAt; }
    public String getSmtpHost() { return smtpHost; }
    public void setSmtpHost(String smtpHost) { this.smtpHost = smtpHost; }
    public Integer getSmtpPort() { return smtpPort; }
    public void setSmtpPort(Integer smtpPort) { this.smtpPort = smtpPort; }
    public String getSmtpUsername() { return smtpUsername; }
    public void setSmtpUsername(String smtpUsername) { this.smtpUsername = smtpUsername; }
    public String getEncryptedSmtpPassword() { return encryptedSmtpPassword; }
    public void setEncryptedSmtpPassword(String encryptedSmtpPassword) { this.encryptedSmtpPassword = encryptedSmtpPassword; }
    public String getScopes() { return scopes; }
    public void setScopes(String scopes) { this.scopes = scopes; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getImapHost() { return imapHost; }
    public void setImapHost(String imapHost) { this.imapHost = imapHost; }
    public Integer getImapPort() { return imapPort; }
    public void setImapPort(Integer imapPort) { this.imapPort = imapPort; }
    public boolean isReplyWatchEnabled() { return replyWatchEnabled; }
    public void setReplyWatchEnabled(boolean replyWatchEnabled) { this.replyWatchEnabled = replyWatchEnabled; }
    public Instant getLastInboxSyncAt() { return lastInboxSyncAt; }
    public void setLastInboxSyncAt(Instant lastInboxSyncAt) { this.lastInboxSyncAt = lastInboxSyncAt; }
    public String getLastInboxSyncError() { return lastInboxSyncError; }
    public void setLastInboxSyncError(String lastInboxSyncError) { this.lastInboxSyncError = lastInboxSyncError; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
