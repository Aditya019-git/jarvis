package com.jarvis.application;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApplicationReplyRepository extends JpaRepository<ApplicationReply, String> {
    boolean existsByUserIdAndMessageId(String userId, String messageId);
    List<ApplicationReply> findByApplicationIdAndUserIdOrderByReceivedAtDesc(String applicationId, String userId);
    List<ApplicationReply> findByUserIdAndReadFalseOrderByReceivedAtDesc(String userId);
    Optional<ApplicationReply> findByIdAndUserId(String id, String userId);
    long countByApplicationIdAndUserIdAndReadFalse(String applicationId, String userId);
}
