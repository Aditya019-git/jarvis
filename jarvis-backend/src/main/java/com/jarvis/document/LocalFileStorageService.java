package com.jarvis.document;

import com.jarvis.common.ApiException;
import com.jarvis.config.JarvisProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;
import java.util.UUID;

/**
 * Hybrid persistent file storage:
 * - Persists every uploaded file permanently in PostgreSQL/H2 (stored_file_blobs) so files survive
 *   ephemeral container restarts on cloud free tiers (Render Free + Neon).
 * - Uses local filesystem as a fast read-through cache and fallback for legacy local-only files.
 */
@Service
public class LocalFileStorageService implements FileStorageService {

    private static final Logger log = LoggerFactory.getLogger(LocalFileStorageService.class);

    private final Path rootDir;
    private final StoredFileBlobRepository blobRepository;

    public LocalFileStorageService(JarvisProperties properties, StoredFileBlobRepository blobRepository) {
        this.blobRepository = blobRepository;
        this.rootDir = Paths.get(properties.getStorage().getRoot()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.rootDir);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create storage root directory: " + this.rootDir, e);
        }
    }

    @Override
    public String store(String category, String extension, byte[] content) {
        String safeCategory = category.replaceAll("[^a-zA-Z0-9_-]", "");
        String safeExt = (extension == null || extension.isBlank()) ? "bin" : extension.replaceAll("[^a-zA-Z0-9]", "").toLowerCase();
        String storageKey = safeCategory + "/" + UUID.randomUUID() + "." + safeExt;

        // 1. Persist permanently in database blob table
        blobRepository.save(new StoredFileBlob(storageKey, content));

        // 2. Write local filesystem cache (best-effort)
        Path target = resolvePath(storageKey);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException e) {
            log.warn("Stored blob {} in DB, but could not write local cache {}: {}", storageKey, target, e.getMessage());
        }
        return storageKey;
    }

    @Override
    public byte[] load(String storageKey) {
        Path target = resolvePath(storageKey);

        // 1. Fast path: local disk cache (also preserves existing local dev files)
        if (Files.exists(target)) {
            try {
                return Files.readAllBytes(target);
            } catch (IOException e) {
                log.warn("Failed reading local cache for {}, falling back to DB blob: {}", storageKey, e.getMessage());
            }
        }

        // 2. Persistent DB blob (auto-rehydrates ephemeral cloud filesystem after restart)
        Optional<StoredFileBlob> blob = blobRepository.findById(storageKey);
        if (blob.isPresent() && blob.get().getContent() != null) {
            byte[] bytes = blob.get().getContent();
            try {
                Files.createDirectories(target.getParent());
                Files.write(target, bytes);
            } catch (Exception ignored) {
            }
            return bytes;
        }

        throw ApiException.notFound("Stored file not found");
    }

    @Override
    public Path resolvePath(String storageKey) {
        if (storageKey == null || storageKey.isBlank() || storageKey.contains("..")) {
            throw ApiException.badRequest("Invalid storage key");
        }
        Path resolved = rootDir.resolve(storageKey).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw ApiException.forbidden("Invalid storage path");
        }
        return resolved;
    }

    @Override
    public void deleteQuietly(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }
        try {
            Files.deleteIfExists(resolvePath(storageKey));
        } catch (Exception ignored) {
        }
        try {
            if (blobRepository.existsById(storageKey)) {
                blobRepository.deleteById(storageKey);
            }
        } catch (Exception ignored) {
        }
    }
}
