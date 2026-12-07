package com.jarvis.profile;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProfessionalProfileRepository extends JpaRepository<ProfessionalProfile, String> {
    List<ProfessionalProfile> findByUserIdOrderByUpdatedAtDesc(String userId);
    List<ProfessionalProfile> findByUserIdAndStatusOrderByUpdatedAtDesc(String userId, ProfileStatus status);
    Optional<ProfessionalProfile> findByIdAndUserId(String id, String userId);
}
