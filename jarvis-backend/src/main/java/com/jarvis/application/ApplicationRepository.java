package com.jarvis.application;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApplicationRepository extends JpaRepository<Application, String> {
    List<Application> findByUserIdOrderByCreatedAtDesc(String userId);
    Optional<Application> findByIdAndUserId(String id, String userId);
    long countByUserId(String userId);
}
