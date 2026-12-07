package com.jarvis.ai;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "system_governance_config")
public class SystemGovernanceConfig {

    public static final String SINGLETON_ID = "default";

    @Id
    @Column(length = 36)
    private String id = SINGLETON_ID;

    @Column(name = "default_gemini_model", nullable = false, length = 100)
    private String defaultGeminiModel = "gemini-3.5-flash-lite";

    @Column(name = "daily_shared_budget_usd", nullable = false, precision = 12, scale = 4)
    private BigDecimal dailySharedBudgetUsd = new BigDecimal("10.0000");

    @Column(name = "monthly_shared_budget_usd", nullable = false, precision = 12, scale = 4)
    private BigDecimal monthlySharedBudgetUsd = new BigDecimal("100.0000");

    @Column(name = "owner_reserved_budget_percent", nullable = false)
    private int ownerReservedBudgetPercent = 30;

    @Column(name = "owner_inactivity_timeout_minutes", nullable = false)
    private int ownerInactivityTimeoutMinutes = 5;

    @Column(name = "provider_rpm_limit", nullable = false)
    private int providerRpmLimit = 30;

    @Column(name = "max_concurrent_ai_calls", nullable = false)
    private int maxConcurrentAiCalls = 4;

    @Column(name = "member_ai_globally_paused", nullable = false)
    private boolean memberAiGloballyPaused = false;

    @Column(name = "default_member_daily_requests", nullable = false)
    private int defaultMemberDailyRequests = 50;

    @Column(name = "default_member_monthly_requests", nullable = false)
    private int defaultMemberMonthlyRequests = 500;

    @Column(name = "default_member_daily_tokens", nullable = false)
    private long defaultMemberDailyTokens = 250000L;

    @Column(name = "default_member_monthly_tokens", nullable = false)
    private long defaultMemberMonthlyTokens = 3000000L;

    @Column(name = "default_member_daily_cost_usd", nullable = false, precision = 12, scale = 4)
    private BigDecimal defaultMemberDailyCostUsd = new BigDecimal("2.0000");

    @Column(name = "default_member_monthly_cost_usd", nullable = false, precision = 12, scale = 4)
    private BigDecimal defaultMemberMonthlyCostUsd = new BigDecimal("20.0000");

    @Column(name = "retention_days_originals", nullable = false)
    private int retentionDaysOriginals = 365;

    @Column(name = "retention_days_variants", nullable = false)
    private int retentionDaysVariants = 180;

    @Column(name = "retention_days_applications", nullable = false)
    private int retentionDaysApplications = 730;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getDefaultGeminiModel() { return defaultGeminiModel; }
    public void setDefaultGeminiModel(String defaultGeminiModel) { this.defaultGeminiModel = defaultGeminiModel; }
    public BigDecimal getDailySharedBudgetUsd() { return dailySharedBudgetUsd; }
    public void setDailySharedBudgetUsd(BigDecimal dailySharedBudgetUsd) { this.dailySharedBudgetUsd = dailySharedBudgetUsd; }
    public BigDecimal getMonthlySharedBudgetUsd() { return monthlySharedBudgetUsd; }
    public void setMonthlySharedBudgetUsd(BigDecimal monthlySharedBudgetUsd) { this.monthlySharedBudgetUsd = monthlySharedBudgetUsd; }
    public int getOwnerReservedBudgetPercent() { return ownerReservedBudgetPercent; }
    public void setOwnerReservedBudgetPercent(int ownerReservedBudgetPercent) { this.ownerReservedBudgetPercent = ownerReservedBudgetPercent; }
    public int getOwnerInactivityTimeoutMinutes() { return ownerInactivityTimeoutMinutes; }
    public void setOwnerInactivityTimeoutMinutes(int ownerInactivityTimeoutMinutes) { this.ownerInactivityTimeoutMinutes = ownerInactivityTimeoutMinutes; }
    public int getProviderRpmLimit() { return providerRpmLimit; }
    public void setProviderRpmLimit(int providerRpmLimit) { this.providerRpmLimit = providerRpmLimit; }
    public int getMaxConcurrentAiCalls() { return maxConcurrentAiCalls; }
    public void setMaxConcurrentAiCalls(int maxConcurrentAiCalls) { this.maxConcurrentAiCalls = maxConcurrentAiCalls; }
    public boolean isMemberAiGloballyPaused() { return memberAiGloballyPaused; }
    public void setMemberAiGloballyPaused(boolean memberAiGloballyPaused) { this.memberAiGloballyPaused = memberAiGloballyPaused; }
    public int getDefaultMemberDailyRequests() { return defaultMemberDailyRequests; }
    public void setDefaultMemberDailyRequests(int defaultMemberDailyRequests) { this.defaultMemberDailyRequests = defaultMemberDailyRequests; }
    public int getDefaultMemberMonthlyRequests() { return defaultMemberMonthlyRequests; }
    public void setDefaultMemberMonthlyRequests(int defaultMemberMonthlyRequests) { this.defaultMemberMonthlyRequests = defaultMemberMonthlyRequests; }
    public long getDefaultMemberDailyTokens() { return defaultMemberDailyTokens; }
    public void setDefaultMemberDailyTokens(long defaultMemberDailyTokens) { this.defaultMemberDailyTokens = defaultMemberDailyTokens; }
    public long getDefaultMemberMonthlyTokens() { return defaultMemberMonthlyTokens; }
    public void setDefaultMemberMonthlyTokens(long defaultMemberMonthlyTokens) { this.defaultMemberMonthlyTokens = defaultMemberMonthlyTokens; }
    public BigDecimal getDefaultMemberDailyCostUsd() { return defaultMemberDailyCostUsd; }
    public void setDefaultMemberDailyCostUsd(BigDecimal defaultMemberDailyCostUsd) { this.defaultMemberDailyCostUsd = defaultMemberDailyCostUsd; }
    public BigDecimal getDefaultMemberMonthlyCostUsd() { return defaultMemberMonthlyCostUsd; }
    public void setDefaultMemberMonthlyCostUsd(BigDecimal defaultMemberMonthlyCostUsd) { this.defaultMemberMonthlyCostUsd = defaultMemberMonthlyCostUsd; }
    public int getRetentionDaysOriginals() { return retentionDaysOriginals; }
    public void setRetentionDaysOriginals(int retentionDaysOriginals) { this.retentionDaysOriginals = retentionDaysOriginals; }
    public int getRetentionDaysVariants() { return retentionDaysVariants; }
    public void setRetentionDaysVariants(int retentionDaysVariants) { this.retentionDaysVariants = retentionDaysVariants; }
    public int getRetentionDaysApplications() { return retentionDaysApplications; }
    public void setRetentionDaysApplications(int retentionDaysApplications) { this.retentionDaysApplications = retentionDaysApplications; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
