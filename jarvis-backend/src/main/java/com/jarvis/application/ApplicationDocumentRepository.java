package com.jarvis.application;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ApplicationDocumentRepository extends JpaRepository<ApplicationDocument, String> {
    List<ApplicationDocument> findByApplicationIdAndUserIdOrderByCreatedAtDesc(String applicationId, String userId);
}
