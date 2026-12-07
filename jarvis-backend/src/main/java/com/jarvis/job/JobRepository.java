package com.jarvis.job;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface JobRepository extends JpaRepository<Job, String> {
    List<Job> findByUserIdOrderByCreatedAtDesc(String userId);
    Optional<Job> findByIdAndUserId(String id, String userId);
}
