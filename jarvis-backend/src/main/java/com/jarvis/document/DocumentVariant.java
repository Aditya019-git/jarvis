package com.jarvis.document;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "document_variants")
public class DocumentVariant {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "source_document_id", nullable = false, length = 36)
    private String sourceDocumentId;

    @Column(name = "application_id", length = 36)
    private String applicationId;

    @Column(name = "generated_filename", nullable = false)
    private String generatedFilename;

    @Column(name = "storage_key", nullable = false, length = 500)
    private String storageKey;

    @Column(name = "content_type", nullable = false, length = 120)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "checksum_sha256", nullable = false, length = 64)
    private String checksumSha256;

    @Column(name = "target_max_size_kb")
    private Integer targetMaxSizeKb;

    @Column(name = "compression_applied", nullable = false)
    private boolean compressionApplied = false;

    @Column(name = "readability_verified", nullable = false)
    private boolean readabilityVerified = true;

    @Column(name = "processing_status", nullable = false, length = 32)
    private String processingStatus = "READY";

    @Column(name = "processing_notes", length = 500)
    private String processingNotes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getSourceDocumentId() { return sourceDocumentId; }
    public void setSourceDocumentId(String sourceDocumentId) { this.sourceDocumentId = sourceDocumentId; }
    public String getApplicationId() { return applicationId; }
    public void setApplicationId(String applicationId) { this.applicationId = applicationId; }
    public String getGeneratedFilename() { return generatedFilename; }
    public void setGeneratedFilename(String generatedFilename) { this.generatedFilename = generatedFilename; }
    public String getStorageKey() { return storageKey; }
    public void setStorageKey(String storageKey) { this.storageKey = storageKey; }
    public String getContentType() { return contentType; }
    public void setContentType(String contentType) { this.contentType = contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }
    public String getChecksumSha256() { return checksumSha256; }
    public void setChecksumSha256(String checksumSha256) { this.checksumSha256 = checksumSha256; }
    public Integer getTargetMaxSizeKb() { return targetMaxSizeKb; }
    public void setTargetMaxSizeKb(Integer targetMaxSizeKb) { this.targetMaxSizeKb = targetMaxSizeKb; }
    public boolean isCompressionApplied() { return compressionApplied; }
    public void setCompressionApplied(boolean compressionApplied) { this.compressionApplied = compressionApplied; }
    public boolean isReadabilityVerified() { return readabilityVerified; }
    public void setReadabilityVerified(boolean readabilityVerified) { this.readabilityVerified = readabilityVerified; }
    public String getProcessingStatus() { return processingStatus; }
    public void setProcessingStatus(String processingStatus) { this.processingStatus = processingStatus; }
    public String getProcessingNotes() { return processingNotes; }
    public void setProcessingNotes(String processingNotes) { this.processingNotes = processingNotes; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
