package com.jarvis.ai;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_quotas")
public class UserQuota {

    @Id
    @Column(length = 36)
    private String id = UUID.randomUUID().toString();

    @Column(name = "user_id", nullable = false, unique = true, length = 36)
    private String userId;

    @Column(name = "daily_request_limit", nullable = false)
    private int dailyRequestLimit = 50;

    @Column(name = "monthly_request_limit", nullable = false)
    private int monthlyRequestLimit = 500;

    @Column(name = "daily_token_limit", nullable = false)
    private long dailyTokenLimit = 250000L;

    @Column(name = "monthly_token_limit", nullable = false)
    private long monthlyTokenLimit = 3000000L;

    @Column(name = "daily_cost_limit_usd", nullable = false, precision = 12, scale = 4)
    private BigDecimal dailyCostLimitUsd = new BigDecimal("2.0000");

    @Column(name = "monthly_cost_limit_usd", nullable = false, precision = 12, scale = 4)
    private BigDecimal monthlyCostLimitUsd = new BigDecimal("20.0000");

    @Column(name = "ai_access_paused", nullable = false)
    private boolean aiAccessPaused = false;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public int getDailyRequestLimit() { return dailyRequestLimit; }
    public void setDailyRequestLimit(int dailyRequestLimit) { this.dailyRequestLimit = dailyRequestLimit; }
    public int getMonthlyRequestLimit() { return monthlyRequestLimit; }
    public void setMonthlyRequestLimit(int monthlyRequestLimit) { this.monthlyRequestLimit = monthlyRequestLimit; }
    public long getDailyTokenLimit() { return dailyTokenLimit; }
    public void setDailyTokenLimit(long dailyTokenLimit) { this.dailyTokenLimit = dailyTokenLimit; }
    public long getMonthlyTokenLimit() { return monthlyTokenLimit; }
    public void setMonthlyTokenLimit(long monthlyTokenLimit) { this.monthlyTokenLimit = monthlyTokenLimit; }
    public BigDecimal getDailyCostLimitUsd() { return dailyCostLimitUsd; }
    public void setDailyCostLimitUsd(BigDecimal dailyCostLimitUsd) { this.dailyCostLimitUsd = dailyCostLimitUsd; }
    public BigDecimal getMonthlyCostLimitUsd() { return monthlyCostLimitUsd; }
    public void setMonthlyCostLimitUsd(BigDecimal monthlyCostLimitUsd) { this.monthlyCostLimitUsd = monthlyCostLimitUsd; }
    public boolean isAiAccessPaused() { return aiAccessPaused; }
    public void setAiAccessPaused(boolean aiAccessPaused) { this.aiAccessPaused = aiAccessPaused; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
