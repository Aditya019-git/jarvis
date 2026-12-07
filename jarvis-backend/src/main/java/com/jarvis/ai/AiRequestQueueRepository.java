package com.jarvis.ai;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AiRequestQueueRepository extends JpaRepository<AiRequestQueue, String> {
    List<AiRequestQueue> findTop50ByOrderByQueuedAtDesc();
    List<AiRequestQueue> findTop20ByUserIdOrderByQueuedAtDesc(String userId);
    long countByStatusIn(List<String> statuses);
}
