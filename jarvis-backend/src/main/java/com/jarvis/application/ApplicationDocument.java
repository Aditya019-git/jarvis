package com.jarvis.application;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "application_documents")
public class ApplicationDocument {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @Column(name = "application_id", nullable = false, length = 36)
    private String applicationId;

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "source_document_id", nullable = false, length = 36)
    private String sourceDocumentId;

    @Column(name = "variant_document_id", length = 36)
    private String variantDocumentId;

    @Column(name = "original_filename", nullable = false)
    private String originalFilename;

    @Column(name = "submitted_filename", nullable = false)
    private String submittedFilename;

    @Column(name = "submitted_size_bytes", nullable = false)
    private long submittedSizeBytes;

    @Column(name = "checksum_sha256", nullable = false, length = 64)
    private String checksumSha256;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getApplicationId() { return applicationId; }
    public void setApplicationId(String applicationId) { this.applicationId = applicationId; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getSourceDocumentId() { return sourceDocumentId; }
    public void setSourceDocumentId(String sourceDocumentId) { this.sourceDocumentId = sourceDocumentId; }
    public String getVariantDocumentId() { return variantDocumentId; }
    public void setVariantDocumentId(String variantDocumentId) { this.variantDocumentId = variantDocumentId; }
    public String getOriginalFilename() { return originalFilename; }
    public void setOriginalFilename(String originalFilename) { this.originalFilename = originalFilename; }
    public String getSubmittedFilename() { return submittedFilename; }
    public void setSubmittedFilename(String submittedFilename) { this.submittedFilename = submittedFilename; }
    public long getSubmittedSizeBytes() { return submittedSizeBytes; }
    public void setSubmittedSizeBytes(long submittedSizeBytes) { this.submittedSizeBytes = submittedSizeBytes; }
    public String getChecksumSha256() { return checksumSha256; }
    public void setChecksumSha256(String checksumSha256) { this.checksumSha256 = checksumSha256; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
