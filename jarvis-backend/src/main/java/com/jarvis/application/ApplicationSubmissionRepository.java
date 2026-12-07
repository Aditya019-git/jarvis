package com.jarvis.application;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ApplicationSubmissionRepository extends JpaRepository<ApplicationSubmission, String> {
    List<ApplicationSubmission> findByApplicationIdAndUserIdOrderByAttemptedAtDesc(String applicationId, String userId);
}
