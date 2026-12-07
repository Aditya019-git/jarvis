package com.jarvis.document;

import com.jarvis.common.ApiException;
import com.jarvis.config.JarvisProperties;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

@Service
public class LocalFileStorageService implements FileStorageService {

    private final Path rootDir;

    public LocalFileStorageService(JarvisProperties properties) {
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
        Path target = resolvePath(storageKey);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
            return storageKey;
        } catch (IOException e) {
            throw ApiException.badRequest("Failed to write file to private storage: " + e.getMessage());
        }
    }

    @Override
    public byte[] load(String storageKey) {
        Path target = resolvePath(storageKey);
        if (!Files.exists(target)) {
            throw ApiException.notFound("Stored file not found");
        }
        try {
            return Files.readAllBytes(target);
        } catch (IOException e) {
            throw ApiException.badRequest("Failed to read stored file");
        }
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
    }
}
