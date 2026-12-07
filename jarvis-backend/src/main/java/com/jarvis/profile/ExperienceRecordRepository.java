package com.jarvis.profile;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ExperienceRecordRepository extends JpaRepository<ExperienceRecord, String> {
    List<ExperienceRecord> findByUserIdOrderByStartDateDesc(String userId);
    Optional<ExperienceRecord> findByIdAndUserId(String id, String userId);
}
