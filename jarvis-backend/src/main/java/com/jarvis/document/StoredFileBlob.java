package com.jarvis.document;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Persistent database-backed binary blob for uploaded documents, variants, photos, and screenshots.
 * Uses BYTEA directly (without @Lob) for clean PostgreSQL 16 and H2 PostgreSQL-mode compatibility.
 */
@Entity
@Table(name = "stored_file_blobs")
public class StoredFileBlob {

    @Id
    @Column(name = "storage_key", length = 500)
    private String storageKey;

    @Column(name = "content", nullable = false, columnDefinition = "BYTEA")
    private byte[] content;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public StoredFileBlob() {}

    public StoredFileBlob(String storageKey, byte[] content) {
        this.storageKey = storageKey;
        this.content = content;
        this.sizeBytes = content != null ? content.length : 0L;
        this.createdAt = Instant.now();
    }

    public String getStorageKey() { return storageKey; }
    public void setStorageKey(String storageKey) { this.storageKey = storageKey; }
    public byte[] getContent() { return content; }
    public void setContent(byte[] content) { this.content = content; }
    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
