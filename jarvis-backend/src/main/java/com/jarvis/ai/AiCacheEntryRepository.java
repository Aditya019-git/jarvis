package com.jarvis.ai;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;

public interface AiCacheEntryRepository extends JpaRepository<AiCacheEntry, String> {
    Optional<AiCacheEntry> findByUserIdAndCacheKeyHashAndExpiresAtAfter(String userId, String cacheKeyHash, Instant now);
}
