package com.jarvis.communication;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CheckedInboxMessageRepository extends JpaRepository<CheckedInboxMessage, String> {
    boolean existsByUserIdAndMessageId(String userId, String messageId);
}
