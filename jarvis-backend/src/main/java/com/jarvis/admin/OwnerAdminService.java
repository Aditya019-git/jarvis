package com.jarvis.admin;

import com.jarvis.ai.*;
import com.jarvis.auth.*;
import com.jarvis.automation.PlaywrightWorkerClient;
import com.jarvis.common.ApiException;
import com.jarvis.common.AuditLog;
import com.jarvis.common.AuditLogRepository;
import com.jarvis.common.AuditService;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Owner administration & governance (FR-078..FR-091, AC-012, AC-013).
 * Strictly honors FR-090: Owner never gets access to members' private resumes, messages, or personal details.
 */
@Service
public class OwnerAdminService {

    private final UserRepository userRepository;
    private final MemberInvitationRepository invitationRepository;
    private final SystemGovernanceConfigRepository configRepository;
    private final UserQuotaRepository userQuotaRepository;
    private final AiUsageLogRepository usageRepository;
    private final AiRequestQueueRepository queueRepository;
    private final AiSchedulerService aiSchedulerService;
    private final GeminiClientService geminiClient;
    private final PlaywrightWorkerClient workerClient;
    private final OwnerActivityTracker ownerActivityTracker;
    private final AuditLogRepository auditLogRepository;
    private final AuditService auditService;

    public OwnerAdminService(
            UserRepository userRepository,
            MemberInvitationRepository invitationRepository,
            SystemGovernanceConfigRepository configRepository,
            UserQuotaRepository userQuotaRepository,
            AiUsageLogRepository usageRepository,
            AiRequestQueueRepository queueRepository,
            AiSchedulerService aiSchedulerService,
            GeminiClientService geminiClient,
            PlaywrightWorkerClient workerClient,
            OwnerActivityTracker ownerActivityTracker,
            AuditLogRepository auditLogRepository,
            AuditService auditService) {
        this.userRepository = userRepository;
        this.invitationRepository = invitationRepository;
        this.configRepository = configRepository;
        this.userQuotaRepository = userQuotaRepository;
        this.usageRepository = usageRepository;
        this.queueRepository = queueRepository;
        this.aiSchedulerService = aiSchedulerService;
        this.geminiClient = geminiClient;
        this.workerClient = workerClient;
        this.ownerActivityTracker = ownerActivityTracker;
        this.auditLogRepository = auditLogRepository;
        this.auditService = auditService;
    }

    public Map<String, Object> getGovernanceOverview() {
        SystemGovernanceConfig cfg = aiSchedulerService.getConfig();
        Instant dayStart = LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant monthStart = LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1).atStartOfDay().toInstant(ZoneOffset.UTC);

        BigDecimal dailyCost = usageRepository.sumGlobalCostSince(dayStart);
        BigDecimal monthlyCost = usageRepository.sumGlobalCostSince(monthStart);
        long dailyRequests = usageRepository.countGlobalRequestsSince(dayStart);
        long monthlyRequests = usageRepository.countGlobalRequestsSince(monthStart);
        long dailyCached = usageRepository.countCachedRequestsSince(dayStart);
        long monthlyTokens = usageRepository.sumGlobalTokensSince(monthStart);

        // Breakdown by task & model (aggregate only)
        List<AiUsageLog> recentUsage = usageRepository.findTop100ByOrderByCreatedAtDesc();
        Map<String, Long> byTask = new LinkedHashMap<>();
        Map<String, Long> byModel = new LinkedHashMap<>();
        for (AiUsageLog u : recentUsage) {
            byTask.merge(u.getTaskType(), 1L, Long::sum);
            byModel.merge(u.getModelName(), 1L, Long::sum);
        }

        Map<String, Object> serviceStatus = new LinkedHashMap<>();
        serviceStatus.put("backend", "UP");
        serviceStatus.put("database", "UP");
        serviceStatus.put("geminiApiMode", geminiClient.isConfigured() ? "LIVE_GEMINI_API" : "LOCAL_HEURISTIC_FALLBACK");
        serviceStatus.put("playwrightWorker", workerClient.isHealthy() ? "UP" : "OFFLINE");

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("config", cfg);
        out.put("ownerActive", ownerActivityTracker.isOwnerActive(cfg.getOwnerInactivityTimeoutMinutes()));
        out.put("lastOwnerActivity", ownerActivityTracker.getLastOwnerActivity());
        out.put("liveQueueDepth", aiSchedulerService.getCurrentQueueDepth());
        out.put("activeAiWorkers", aiSchedulerService.getActiveWorkersCount());
        out.put("dailyCostUsedUsd", dailyCost);
        out.put("monthlyCostUsedUsd", monthlyCost);
        out.put("dailyRequests", dailyRequests);
        out.put("monthlyRequests", monthlyRequests);
        out.put("dailyCachedRequests", dailyCached);
        out.put("monthlyTokens", monthlyTokens);
        out.put("usageByTask", byTask);
        out.put("usageByModel", byModel);
        out.put("recentQueue", queueRepository.findTop50ByOrderByQueuedAtDesc());
        out.put("serviceStatus", serviceStatus);
        out.put("privacyGuarantee", "Owner dashboard exposes aggregate AI metrics and account status only; members' private resumes, messages, and personal data remain isolated (FR-090).");
        return out;
    }

    public List<Map<String, Object>> listMembers() {
        SystemGovernanceConfig cfg = aiSchedulerService.getConfig();
        Instant dayStart = LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant monthStart = LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1).atStartOfDay().toInstant(ZoneOffset.UTC);

        return userRepository.findAll().stream().map(u -> {
            UserQuota q = aiSchedulerService.getOrCreateUserQuota(u.getId(), u.getRole(), cfg);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", u.getId());
            row.put("email", u.getEmail());
            row.put("fullName", u.getFullName());
            row.put("role", u.getRole());
            row.put("status", u.getStatus());
            row.put("createdAt", u.getCreatedAt());
            row.put("lastActiveAt", u.getLastActiveAt());
            row.put("quota", q);
            row.put("dailyRequestsUsed", usageRepository.countNonCachedRequestsByUserSince(u.getId(), dayStart));
            row.put("dailyCostUsedUsd", usageRepository.sumCostByUserSince(u.getId(), dayStart));
            row.put("monthlyCostUsedUsd", usageRepository.sumCostByUserSince(u.getId(), monthStart));
            return row;
        }).toList();
    }

    @Transactional
    public MemberInvitation inviteMember(String ownerId, String ownerEmail, InviteMemberRequest req) {
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("User with email " + email + " is already registered");
        }
        MemberInvitation invite = new MemberInvitation();
        invite.setEmail(email);
        invite.setInviteCode("JRV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase());
        invite.setInvitedByUserId(ownerId);
        invite.setStatus("PENDING");
        invite.setExpiresAt(Instant.now().plus(7, ChronoUnit.DAYS));
        MemberInvitation saved = invitationRepository.save(invite);

        auditService.record(ownerId, ownerEmail, "ADMIN_INVITE_MEMBER", "MemberInvitation", saved.getId(),
                "SUCCESS", "Invited " + email);
        return saved;
    }

    public List<MemberInvitation> listInvitations() {
        return invitationRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional
    public User setMemberStatus(String ownerId, String ownerEmail, String targetUserId, UserStatus status) {
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> ApiException.notFound("Member not found"));
        if (target.getRole() == UserRole.OWNER) {
            throw ApiException.badRequest("Cannot disable the OWNER account");
        }
        target.setStatus(status);
        target.setUpdatedAt(Instant.now());
        User saved = userRepository.save(target);
        auditService.record(ownerId, ownerEmail, "ADMIN_MEMBER_STATUS", "User", targetUserId,
                "SUCCESS", "Set status=" + status);
        return saved;
    }

    @Transactional
    public void removeMember(String ownerId, String ownerEmail, String targetUserId) {
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> ApiException.notFound("Member not found"));
        if (target.getRole() == UserRole.OWNER) {
            throw ApiException.badRequest("Cannot remove the OWNER account");
        }
        userRepository.delete(target);
        auditService.record(ownerId, ownerEmail, "ADMIN_REMOVE_MEMBER", "User", targetUserId,
                "SUCCESS", "Removed member " + target.getEmail());
    }

    @Transactional
    public SystemGovernanceConfig updateConfig(String ownerId, String ownerEmail, UpdateGovernanceConfigRequest req) {
        SystemGovernanceConfig cfg = aiSchedulerService.getConfig();
        if (req.defaultGeminiModel() != null && !req.defaultGeminiModel().isBlank()) {
            cfg.setDefaultGeminiModel(req.defaultGeminiModel().trim());
        }
        if (req.dailySharedBudgetUsd() != null) cfg.setDailySharedBudgetUsd(req.dailySharedBudgetUsd());
        if (req.monthlySharedBudgetUsd() != null) cfg.setMonthlySharedBudgetUsd(req.monthlySharedBudgetUsd());
        if (req.ownerReservedBudgetPercent() != null) {
            int pct = Math.max(0, Math.min(95, req.ownerReservedBudgetPercent()));
            cfg.setOwnerReservedBudgetPercent(pct);
        }
        if (req.ownerInactivityTimeoutMinutes() != null) {
            cfg.setOwnerInactivityTimeoutMinutes(Math.max(1, req.ownerInactivityTimeoutMinutes()));
        }
        if (req.providerRpmLimit() != null) cfg.setProviderRpmLimit(Math.max(1, req.providerRpmLimit()));
        if (req.maxConcurrentAiCalls() != null) cfg.setMaxConcurrentAiCalls(Math.max(1, Math.min(16, req.maxConcurrentAiCalls())));
        if (req.memberAiGloballyPaused() != null) cfg.setMemberAiGloballyPaused(req.memberAiGloballyPaused());
        if (req.defaultMemberDailyRequests() != null) cfg.setDefaultMemberDailyRequests(Math.max(1, req.defaultMemberDailyRequests()));
        if (req.defaultMemberMonthlyRequests() != null) cfg.setDefaultMemberMonthlyRequests(Math.max(1, req.defaultMemberMonthlyRequests()));
        if (req.defaultMemberDailyCostUsd() != null) cfg.setDefaultMemberDailyCostUsd(req.defaultMemberDailyCostUsd());
        if (req.defaultMemberMonthlyCostUsd() != null) cfg.setDefaultMemberMonthlyCostUsd(req.defaultMemberMonthlyCostUsd());
        if (req.retentionDaysOriginals() != null) cfg.setRetentionDaysOriginals(Math.max(7, req.retentionDaysOriginals()));
        if (req.retentionDaysVariants() != null) cfg.setRetentionDaysVariants(Math.max(7, req.retentionDaysVariants()));
        if (req.retentionDaysApplications() != null) cfg.setRetentionDaysApplications(Math.max(30, req.retentionDaysApplications()));
        cfg.setUpdatedAt(Instant.now());

        SystemGovernanceConfig saved = configRepository.save(cfg);
        auditService.record(ownerId, ownerEmail, "ADMIN_UPDATE_GOVERNANCE", "SystemGovernanceConfig", cfg.getId(),
                "SUCCESS", "Model=" + cfg.getDefaultGeminiModel() + ", dailyBudget=" + cfg.getDailySharedBudgetUsd()
                        + ", ownerReserve=" + cfg.getOwnerReservedBudgetPercent() + "%, memberPaused=" + cfg.isMemberAiGloballyPaused());
        return saved;
    }

    @Transactional
    public UserQuota updateMemberQuota(String ownerId, String ownerEmail, String targetUserId, UpdateMemberQuotaRequest req) {
        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> ApiException.notFound("User not found"));
        UserQuota quota = aiSchedulerService.getOrCreateUserQuota(target.getId(), target.getRole(), aiSchedulerService.getConfig());
        if (req.dailyRequestLimit() != null) quota.setDailyRequestLimit(Math.max(0, req.dailyRequestLimit()));
        if (req.monthlyRequestLimit() != null) quota.setMonthlyRequestLimit(Math.max(0, req.monthlyRequestLimit()));
        if (req.dailyTokenLimit() != null) quota.setDailyTokenLimit(Math.max(0, req.dailyTokenLimit()));
        if (req.monthlyTokenLimit() != null) quota.setMonthlyTokenLimit(Math.max(0, req.monthlyTokenLimit()));
        if (req.dailyCostLimitUsd() != null) quota.setDailyCostLimitUsd(req.dailyCostLimitUsd());
        if (req.monthlyCostLimitUsd() != null) quota.setMonthlyCostLimitUsd(req.monthlyCostLimitUsd());
        if (req.aiAccessPaused() != null) quota.setAiAccessPaused(req.aiAccessPaused());
        quota.setUpdatedAt(Instant.now());

        UserQuota saved = userQuotaRepository.save(quota);
        auditService.record(ownerId, ownerEmail, "ADMIN_UPDATE_MEMBER_QUOTA", "UserQuota", targetUserId,
                "SUCCESS", "dailyReq=" + saved.getDailyRequestLimit() + ", paused=" + saved.isAiAccessPaused());
        return saved;
    }

    public List<AuditLog> recentAuditLogs() {
        return auditLogRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 60)).getContent();
    }

    public record InviteMemberRequest(@NotBlank @Email String email) {}

    public record UpdateGovernanceConfigRequest(
            String defaultGeminiModel,
            BigDecimal dailySharedBudgetUsd,
            BigDecimal monthlySharedBudgetUsd,
            Integer ownerReservedBudgetPercent,
            Integer ownerInactivityTimeoutMinutes,
            Integer providerRpmLimit,
            Integer maxConcurrentAiCalls,
            Boolean memberAiGloballyPaused,
            Integer defaultMemberDailyRequests,
            Integer defaultMemberMonthlyRequests,
            BigDecimal defaultMemberDailyCostUsd,
            BigDecimal defaultMemberMonthlyCostUsd,
            Integer retentionDaysOriginals,
            Integer retentionDaysVariants,
            Integer retentionDaysApplications
    ) {}

    public record UpdateMemberQuotaRequest(
            Integer dailyRequestLimit,
            Integer monthlyRequestLimit,
            Long dailyTokenLimit,
            Long monthlyTokenLimit,
            BigDecimal dailyCostLimitUsd,
            BigDecimal monthlyCostLimitUsd,
            Boolean aiAccessPaused
    ) {}
}
