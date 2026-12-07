package com.jarvis.automation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BrowserAutomationSessionRepository extends JpaRepository<BrowserAutomationSession, String> {
    List<BrowserAutomationSession> findByUserIdOrderByCreatedAtDesc(String userId);
    Optional<BrowserAutomationSession> findByIdAndUserId(String id, String userId);
}
