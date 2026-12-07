package com.jarvis.ai;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public interface AiUsageLogRepository extends JpaRepository<AiUsageLog, String> {

    List<AiUsageLog> findTop50ByUserIdOrderByCreatedAtDesc(String userId);
    List<AiUsageLog> findTop100ByOrderByCreatedAtDesc();

    @Query("SELECT COUNT(a) FROM AiUsageLog a WHERE a.userId = :userId AND a.createdAt >= :since AND a.cached = false AND a.status IN ('SUCCESS', 'FALLBACK')")
    long countNonCachedRequestsByUserSince(@Param("userId") String userId, @Param("since") Instant since);

    @Query("SELECT COALESCE(SUM(a.totalTokens), 0) FROM AiUsageLog a WHERE a.userId = :userId AND a.createdAt >= :since")
    long sumTokensByUserSince(@Param("userId") String userId, @Param("since") Instant since);

    @Query("SELECT COALESCE(SUM(a.estimatedCostUsd), 0) FROM AiUsageLog a WHERE a.userId = :userId AND a.createdAt >= :since")
    BigDecimal sumCostByUserSince(@Param("userId") String userId, @Param("since") Instant since);

    @Query("SELECT COALESCE(SUM(a.estimatedCostUsd), 0) FROM AiUsageLog a WHERE a.createdAt >= :since")
    BigDecimal sumGlobalCostSince(@Param("since") Instant since);

    @Query("SELECT COALESCE(SUM(a.totalTokens), 0) FROM AiUsageLog a WHERE a.createdAt >= :since")
    long sumGlobalTokensSince(@Param("since") Instant since);

    @Query("SELECT COUNT(a) FROM AiUsageLog a WHERE a.createdAt >= :since")
    long countGlobalRequestsSince(@Param("since") Instant since);

    @Query("SELECT COUNT(a) FROM AiUsageLog a WHERE a.createdAt >= :since AND a.cached = true")
    long countCachedRequestsSince(@Param("since") Instant since);
}
