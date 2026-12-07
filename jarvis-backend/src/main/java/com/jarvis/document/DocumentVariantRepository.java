package com.jarvis.document;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DocumentVariantRepository extends JpaRepository<DocumentVariant, String> {
    List<DocumentVariant> findByUserIdOrderByCreatedAtDesc(String userId);
    List<DocumentVariant> findBySourceDocumentIdAndUserIdOrderByCreatedAtDesc(String sourceDocumentId, String userId);
    Optional<DocumentVariant> findByIdAndUserId(String id, String userId);
}
