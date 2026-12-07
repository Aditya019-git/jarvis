package com.jarvis.profile;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_photos")
public class UserPhoto {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @Column(name = "user_id", nullable = false, length = 36)
    private String userId;

    @Column(name = "original_filename", nullable = false)
    private String originalFilename;

    @Column(name = "original_storage_key", nullable = false, length = 500)
    private String originalStorageKey;

    @Column(name = "original_content_type", nullable = false, length = 100)
    private String originalContentType;

    @Column(name = "original_size_bytes", nullable = false)
    private long originalSizeBytes;

    @Column(name = "original_width")
    private Integer originalWidth;

    @Column(name = "original_height")
    private Integer originalHeight;

    @Column(name = "optimized_storage_key", length = 500)
    private String optimizedStorageKey;

    @Column(name = "optimized_content_type", length = 100)
    private String optimizedContentType;

    @Column(name = "optimized_size_bytes")
    private Long optimizedSizeBytes;

    @Column(name = "optimized_width")
    private Integer optimizedWidth;

    @Column(name = "optimized_height")
    private Integer optimizedHeight;

    @Column(name = "checksum_sha256", nullable = false, length = 64)
    private String checksumSha256;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public String getOriginalFilename() { return originalFilename; }
    public void setOriginalFilename(String originalFilename) { this.originalFilename = originalFilename; }
    public String getOriginalStorageKey() { return originalStorageKey; }
    public void setOriginalStorageKey(String originalStorageKey) { this.originalStorageKey = originalStorageKey; }
    public String getOriginalContentType() { return originalContentType; }
    public void setOriginalContentType(String originalContentType) { this.originalContentType = originalContentType; }
    public long getOriginalSizeBytes() { return originalSizeBytes; }
    public void setOriginalSizeBytes(long originalSizeBytes) { this.originalSizeBytes = originalSizeBytes; }
    public Integer getOriginalWidth() { return originalWidth; }
    public void setOriginalWidth(Integer originalWidth) { this.originalWidth = originalWidth; }
    public Integer getOriginalHeight() { return originalHeight; }
    public void setOriginalHeight(Integer originalHeight) { this.originalHeight = originalHeight; }
    public String getOptimizedStorageKey() { return optimizedStorageKey; }
    public void setOptimizedStorageKey(String optimizedStorageKey) { this.optimizedStorageKey = optimizedStorageKey; }
    public String getOptimizedContentType() { return optimizedContentType; }
    public void setOptimizedContentType(String optimizedContentType) { this.optimizedContentType = optimizedContentType; }
    public Long getOptimizedSizeBytes() { return optimizedSizeBytes; }
    public void setOptimizedSizeBytes(Long optimizedSizeBytes) { this.optimizedSizeBytes = optimizedSizeBytes; }
    public Integer getOptimizedWidth() { return optimizedWidth; }
    public void setOptimizedWidth(Integer optimizedWidth) { this.optimizedWidth = optimizedWidth; }
    public Integer getOptimizedHeight() { return optimizedHeight; }
    public void setOptimizedHeight(Integer optimizedHeight) { this.optimizedHeight = optimizedHeight; }
    public String getChecksumSha256() { return checksumSha256; }
    public void setChecksumSha256(String checksumSha256) { this.checksumSha256 = checksumSha256; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
