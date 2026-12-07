package com.jarvis.document;

import java.nio.file.Path;

/**
 * Pluggable private file storage interface (local filesystem for MVP, S3-ready for production - Section 14).
 */
public interface FileStorageService {
    String store(String category, String extension, byte[] content);
    byte[] load(String storageKey);
    Path resolvePath(String storageKey);
    void deleteQuietly(String storageKey);
}
