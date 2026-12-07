package com.jarvis.profile;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EducationRecordRepository extends JpaRepository<EducationRecord, String> {
    List<EducationRecord> findByUserIdOrderByPassingYearDesc(String userId);
    Optional<EducationRecord> findByIdAndUserId(String id, String userId);
}
