package com.jarvis.communication;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConnectedEmailAccountRepository extends JpaRepository<ConnectedEmailAccount, String> {
    List<ConnectedEmailAccount> findByUserIdOrderByCreatedAtDesc(String userId);
    Optional<ConnectedEmailAccount> findByIdAndUserId(String id, String userId);
    List<ConnectedEmailAccount> findByReplyWatchEnabledTrueAndStatus(String status);
}
