package com.jarvis.communication;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserNotificationRepository extends JpaRepository<UserNotification, String> {
    List<UserNotification> findTop40ByUserIdOrderByCreatedAtDesc(String userId);
    List<UserNotification> findByUserIdAndReadFalseOrderByCreatedAtDesc(String userId);
    long countByUserIdAndReadFalse(String userId);
    Optional<UserNotification> findByIdAndUserId(String id, String userId);
    boolean existsByUserIdAndExternalMessageId(String userId, String externalMessageId);
}
