package com.jarvis.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jarvis.auth.OwnerActivityTracker;
import com.jarvis.auth.UserRole;
import com.jarvis.common.ApiException;
import com.jarvis.common.EncryptionService;
import com.jarvis.config.JarvisProperties;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * Owner-priority AI Scheduler, Quota & Budget Governance, Provider Rate-Limit Guard, and User-Scoped Response Cache
 * (FR-078..FR-087, BR-009, Section 8.3, AC-012..AC-014).
 */
@Service
public class AiSchedulerService {

    private static final Logger log = LoggerFactory.getLogger(AiSchedulerService.class);

    private final SystemGovernanceConfigRepository configRepository;
    private final UserQuotaRepository userQuotaRepository;
    private final AiRequestQueueRepository queueRepository;
    private final AiUsageLogRepository usageRepository;
    private final AiCacheEntryRepository cacheRepository;
    private final OwnerActivityTracker ownerActivityTracker;
    private final GeminiClientService geminiClient;
    private final EncryptionService encryptionService;
    private final ObjectMapper objectMapper;
    private final JarvisProperties properties;

    private final PriorityBlockingQueue<ScheduledTask> priorityQueue = new PriorityBlockingQueue<>();
    private final ExecutorService dispatcherExecutor;
    private final ExecutorService workerPool;
    private final AtomicLong sequenceGenerator = new AtomicLong(0);
    private final AtomicInteger activeWorkers = new AtomicInteger(0);
    private final Deque<Long> providerRequestTimestamps = new ArrayDeque<>();
    private volatile boolean running = true;

    public AiSchedulerService(
            SystemGovernanceConfigRepository configRepository,
            UserQuotaRepository userQuotaRepository,
            AiRequestQueueRepository queueRepository,
            AiUsageLogRepository usageRepository,
            AiCacheEntryRepository cacheRepository,
            OwnerActivityTracker ownerActivityTracker,
            GeminiClientService geminiClient,
            EncryptionService encryptionService,
            ObjectMapper objectMapper,
            JarvisProperties properties) {
        this.configRepository = configRepository;
        this.userQuotaRepository = userQuotaRepository;
        this.queueRepository = queueRepository;
        this.usageRepository = usageRepository;
        this.cacheRepository = cacheRepository;
        this.ownerActivityTracker = ownerActivityTracker;
        this.geminiClient = geminiClient;
        this.encryptionService = encryptionService;
        this.objectMapper = objectMapper;
        this.properties = properties;

        this.workerPool = Executors.newFixedThreadPool(4, r -> {
            Thread t = new Thread(r, "jarvis-ai-worker");
            t.setDaemon(true);
            return t;
        });
        this.dispatcherExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "jarvis-ai-dispatcher");
            t.setDaemon(true);
            return t;
        });
        this.dispatcherExecutor.submit(this::dispatchLoop);
    }

    @PreDestroy
    public void shutdown() {
        running = false;
        dispatcherExecutor.shutdownNow();
        workerPool.shutdownNow();
    }

    public record AiExecutionOutcome(
            JsonNode payload,
            String provider,
            String modelName,
            boolean cached,
            String requestId,
            int priorityScore
    ) {}

    private static class ScheduledTask implements Comparable<ScheduledTask> {
        final int priorityScore;
        final long sequence;
        final Runnable work;

        ScheduledTask(int priorityScore, long sequence, Runnable work) {
            this.priorityScore = priorityScore;
            this.sequence = sequence;
            this.work = work;
        }

        @Override
        public int compareTo(ScheduledTask other) {
            int cmp = Integer.compare(other.priorityScore, this.priorityScore); // Higher priority first
            if (cmp != 0) return cmp;
            return Long.compare(this.sequence, other.sequence); // FIFO within same priority
        }
    }

    public int computePriorityScore(UserRole role, boolean background) {
        if (background) {
            return role == UserRole.OWNER ? 50 : 10;
        }
        SystemGovernanceConfig cfg = getConfig();
        if (role == UserRole.OWNER) {
            return ownerActivityTracker.isOwnerActive(cfg.getOwnerInactivityTimeoutMinutes()) ? 100 : 80;
        }
        return 40;
    }

    public AiExecutionOutcome executeJsonTask(
            String userId,
            UserRole userRole,
            String taskType,
            String cacheInputFingerprint,
            String systemInstruction,
            String userPrompt,
            byte[] imageBytes,
            String imageMimeType,
            Supplier<JsonNode> localFallbackSupplier) {

        SystemGovernanceConfig cfg = getConfig();
        String modelName = cfg.getDefaultGeminiModel();

        // 1. Safe per-user cache check (FR-084)
        String cacheKeyHash = encryptionService.sha256Hex(taskType + "|" + modelName + "|" + cacheInputFingerprint);
        Optional<AiCacheEntry> cached = cacheRepository.findByUserIdAndCacheKeyHashAndExpiresAtAfter(userId, cacheKeyHash, Instant.now());
        if (cached.isPresent()) {
            try {
                JsonNode cachedJson = objectMapper.readTree(cached.get().getResponseJson());
                logUsage(userId, null, modelName, taskType, 0, 0, 0, BigDecimal.ZERO, true, "SUCCESS", 0, null);
                return new AiExecutionOutcome(cachedJson, "CACHE", modelName, true, null, computePriorityScore(userRole, false));
            } catch (Exception ignored) {
                // Corrupt cache entry; proceed with fresh call
            }
        }

        // 2. Enforce quotas, member pause, and owner-reserved shared budgets (FR-081, FR-082, FR-087)
        int priorityScore = computePriorityScore(userRole, false);
        AiRequestQueue queueEntry = new AiRequestQueue();
        queueEntry.setUserId(userId);
        queueEntry.setUserRole(userRole.name());
        queueEntry.setTaskType(taskType);
        queueEntry.setPriorityScore(priorityScore);
        queueEntry.setStatus("QUEUED");

        try {
            enforceQuotasAndBudget(userId, userRole, cfg);
        } catch (ApiException ex) {
            queueEntry.setStatus("REJECTED_QUOTA");
            queueEntry.setReason(ex.getMessage());
            queueEntry.setCompletedAt(Instant.now());
            queueRepository.save(queueEntry);
            logUsage(userId, queueEntry.getId(), modelName, taskType, 0, 0, 0, BigDecimal.ZERO, false, "QUOTA_EXCEEDED", 0, ex.getMessage());
            throw ex;
        }

        queueEntry = queueRepository.save(queueEntry);
        final String reqId = queueEntry.getId();

        // 3. Submit into priority queue
        CompletableFuture<AiExecutionOutcome> future = new CompletableFuture<>();
        priorityQueue.offer(new ScheduledTask(priorityScore, sequenceGenerator.incrementAndGet(), () -> {
            long t0 = System.currentTimeMillis();
            AiRequestQueue entry = queueRepository.findById(reqId).orElse(null);
            if (entry != null) {
                entry.setStatus("RUNNING");
                entry.setStartedAt(Instant.now());
                queueRepository.save(entry);
            }
            try {
                // Enforce provider RPM limit for EVERYONE including Owner (FR-086, BR-009)
                acquireProviderRateLimitSlot(cfg.getProviderRpmLimit());

                if (geminiClient.isConfigured()) {
                    try {
                        GeminiClientService.GeminiCallResult res = geminiClient.generateJson(
                                modelName, systemInstruction, userPrompt, imageBytes, imageMimeType);

                        cacheResponse(userId, cacheKeyHash, taskType, res.modelName(), res.rawText());
                        logUsage(userId, reqId, res.modelName(), taskType,
                                res.promptTokens(), res.completionTokens(), res.totalTokens(),
                                res.estimatedCostUsd(), false, "SUCCESS", res.latencyMs(), null);
                        markQueueDone(reqId, "COMPLETED", null);
                        future.complete(new AiExecutionOutcome(res.jsonPayload(), "GEMINI", res.modelName(), false, reqId, priorityScore));
                        return;
                    } catch (Exception geminiEx) {
                        log.warn("Gemini failed for task {}, falling back gracefully: {}", taskType, geminiEx.getMessage());
                        if (localFallbackSupplier != null) {
                            JsonNode fallback = localFallbackSupplier.get();
                            long elapsed = System.currentTimeMillis() - t0;
                            logUsage(userId, reqId, "local-fallback", taskType, 0, 0, 0, BigDecimal.ZERO,
                                    false, "FALLBACK", elapsed, "Gemini unavailable: " + geminiEx.getMessage());
                            markQueueDone(reqId, "COMPLETED", "Used local fallback due to Gemini error");
                            future.complete(new AiExecutionOutcome(fallback, "LOCAL_FALLBACK", "local-fallback", false, reqId, priorityScore));
                            return;
                        }
                        throw geminiEx;
                    }
                } else {
                    // Honest local heuristic fallback when GEMINI_API_KEY is not configured
                    JsonNode fallback = localFallbackSupplier.get();
                    long elapsed = System.currentTimeMillis() - t0;
                    logUsage(userId, reqId, "local-fallback", taskType, 0, 0, 0, BigDecimal.ZERO,
                            false, "FALLBACK", elapsed, "GEMINI_API_KEY not configured");
                    markQueueDone(reqId, "COMPLETED", "Executed with local fallback (GEMINI_API_KEY unset)");
                    future.complete(new AiExecutionOutcome(fallback, "LOCAL_FALLBACK", "local-fallback", false, reqId, priorityScore));
                }
            } catch (Exception ex) {
                long elapsed = System.currentTimeMillis() - t0;
                logUsage(userId, reqId, modelName, taskType, 0, 0, 0, BigDecimal.ZERO, false, "FAILED", elapsed, ex.getMessage());
                markQueueDone(reqId, "FAILED", ex.getMessage());
                future.completeExceptionally(ex);
            }
        }));

        try {
            return future.get(Math.max(15, properties.getGemini().getTimeoutSeconds() + 15), TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof ApiException apiEx) throw apiEx;
            throw ApiException.serviceUnavailable("AI task execution failed: " + e.getCause().getMessage());
        } catch (TimeoutException e) {
            markQueueDone(reqId, "FAILED", "Request timed out waiting in AI queue");
            throw ApiException.serviceUnavailable("AI request timed out in queue. Please try again.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw ApiException.serviceUnavailable("AI request interrupted");
        }
    }

    private void dispatchLoop() {
        while (running) {
            try {
                ScheduledTask task = priorityQueue.take();
                SystemGovernanceConfig cfg = getConfig();
                int maxConcurrent = Math.max(1, cfg.getMaxConcurrentAiCalls());
                while (activeWorkers.get() >= maxConcurrent && running) {
                    Thread.sleep(25);
                }
                activeWorkers.incrementAndGet();
                workerPool.submit(() -> {
                    try {
                        task.work.run();
                    } finally {
                        activeWorkers.decrementAndGet();
                    }
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (Exception ex) {
                log.error("AI dispatcher error: {}", ex.getMessage(), ex);
            }
        }
    }

    private void acquireProviderRateLimitSlot(int providerRpmLimit) {
        int rpm = Math.max(1, providerRpmLimit);
        synchronized (providerRequestTimestamps) {
            long now = System.currentTimeMillis();
            long cutoff = now - 60_000L;
            while (!providerRequestTimestamps.isEmpty() && providerRequestTimestamps.peekFirst() < cutoff) {
                providerRequestTimestamps.pollFirst();
            }
            if (providerRequestTimestamps.size() >= rpm) {
                throw ApiException.tooManyRequests(
                        "Provider rate limit reached (" + rpm + " RPM). Provider limits apply to all accounts including Owner.");
            }
            providerRequestTimestamps.addLast(now);
        }
    }

    public void enforceQuotasAndBudget(String userId, UserRole role, SystemGovernanceConfig cfg) {
        if (role == UserRole.MEMBER && cfg.isMemberAiGloballyPaused()) {
            throw ApiException.quotaExceeded("Member AI access is currently paused by the Jarvis Owner.");
        }

        UserQuota quota = getOrCreateUserQuota(userId, role, cfg);
        if (role == UserRole.MEMBER && quota.isAiAccessPaused()) {
            throw ApiException.quotaExceeded("Your AI access is currently paused by the Jarvis Owner.");
        }

        Instant dayStart = LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant monthStart = LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1).atStartOfDay().toInstant(ZoneOffset.UTC);

        // Per-user quota checks
        long userDailyReq = usageRepository.countNonCachedRequestsByUserSince(userId, dayStart);
        if (userDailyReq >= quota.getDailyRequestLimit()) {
            throw ApiException.quotaExceeded("Daily AI request quota reached (" + userDailyReq + "/" + quota.getDailyRequestLimit() + ").");
        }
        long userMonthlyReq = usageRepository.countNonCachedRequestsByUserSince(userId, monthStart);
        if (userMonthlyReq >= quota.getMonthlyRequestLimit()) {
            throw ApiException.quotaExceeded("Monthly AI request quota reached (" + userMonthlyReq + "/" + quota.getMonthlyRequestLimit() + ").");
        }
        long userDailyTokens = usageRepository.sumTokensByUserSince(userId, dayStart);
        if (userDailyTokens >= quota.getDailyTokenLimit()) {
            throw ApiException.quotaExceeded("Daily AI token limit reached.");
        }
        BigDecimal userDailyCost = usageRepository.sumCostByUserSince(userId, dayStart);
        if (userDailyCost.compareTo(quota.getDailyCostLimitUsd()) >= 0) {
            throw ApiException.quotaExceeded("Daily AI budget limit reached ($" + userDailyCost + "/$" + quota.getDailyCostLimitUsd() + ").");
        }
        BigDecimal userMonthlyCost = usageRepository.sumCostByUserSince(userId, monthStart);
        if (userMonthlyCost.compareTo(quota.getMonthlyCostLimitUsd()) >= 0) {
            throw ApiException.quotaExceeded("Monthly AI budget limit reached ($" + userMonthlyCost + "/$" + quota.getMonthlyCostLimitUsd() + ").");
        }

        // Shared budget + Owner-reserved capacity check (FR-081, FR-082)
        BigDecimal globalDailyCost = usageRepository.sumGlobalCostSince(dayStart);
        BigDecimal globalMonthlyCost = usageRepository.sumGlobalCostSince(monthStart);

        if (globalDailyCost.compareTo(cfg.getDailySharedBudgetUsd()) >= 0) {
            throw ApiException.quotaExceeded("Shared daily AI budget exhausted ($" + globalDailyCost + "/$" + cfg.getDailySharedBudgetUsd() + ").");
        }
        if (globalMonthlyCost.compareTo(cfg.getMonthlySharedBudgetUsd()) >= 0) {
            throw ApiException.quotaExceeded("Shared monthly AI budget exhausted ($" + globalMonthlyCost + "/$" + cfg.getMonthlySharedBudgetUsd() + ").");
        }

        if (role == UserRole.MEMBER) {
            BigDecimal memberFraction = BigDecimal.valueOf(Math.max(0, 100 - cfg.getOwnerReservedBudgetPercent()))
                    .divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
            BigDecimal memberDailyCeiling = cfg.getDailySharedBudgetUsd().multiply(memberFraction);
            BigDecimal memberMonthlyCeiling = cfg.getMonthlySharedBudgetUsd().multiply(memberFraction);

            if (globalDailyCost.compareTo(memberDailyCeiling) >= 0) {
                throw ApiException.quotaExceeded(
                        "Remaining daily AI budget is reserved exclusively for the Jarvis Owner ("
                                + cfg.getOwnerReservedBudgetPercent() + "% owner reserve).");
            }
            if (globalMonthlyCost.compareTo(memberMonthlyCeiling) >= 0) {
                throw ApiException.quotaExceeded(
                        "Remaining monthly AI budget is reserved exclusively for the Jarvis Owner ("
                                + cfg.getOwnerReservedBudgetPercent() + "% owner reserve).");
            }
        }
    }

    public Map<String, Object> getUserAiStatus(String userId, UserRole role) {
        SystemGovernanceConfig cfg = getConfig();
        UserQuota quota = getOrCreateUserQuota(userId, role, cfg);
        Instant dayStart = LocalDate.now(ZoneOffset.UTC).atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant monthStart = LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1).atStartOfDay().toInstant(ZoneOffset.UTC);

        long dailyReqs = usageRepository.countNonCachedRequestsByUserSince(userId, dayStart);
        long monthlyReqs = usageRepository.countNonCachedRequestsByUserSince(userId, monthStart);
        long dailyTokens = usageRepository.sumTokensByUserSince(userId, dayStart);
        BigDecimal dailyCost = usageRepository.sumCostByUserSince(userId, dayStart);
        BigDecimal monthlyCost = usageRepository.sumCostByUserSince(userId, monthStart);

        Map<String, Object> status = new LinkedHashMap<>();
        status.put("geminiConfigured", geminiClient.isConfigured());
        status.put("activeModel", geminiClient.isConfigured() ? cfg.getDefaultGeminiModel() : "local-fallback");
        status.put("ownerActive", ownerActivityTracker.isOwnerActive(cfg.getOwnerInactivityTimeoutMinutes()));
        status.put("yourPriorityScore", computePriorityScore(role, false));
        status.put("queueDepth", priorityQueue.size());
        status.put("activeWorkers", activeWorkers.get());
        status.put("aiPaused", role == UserRole.MEMBER && (cfg.isMemberAiGloballyPaused() || quota.isAiAccessPaused()));
        status.put("dailyRequestsUsed", dailyReqs);
        status.put("dailyRequestLimit", quota.getDailyRequestLimit());
        status.put("monthlyRequestsUsed", monthlyReqs);
        status.put("monthlyRequestLimit", quota.getMonthlyRequestLimit());
        status.put("dailyTokensUsed", dailyTokens);
        status.put("dailyTokenLimit", quota.getDailyTokenLimit());
        status.put("dailyCostUsedUsd", dailyCost);
        status.put("dailyCostLimitUsd", quota.getDailyCostLimitUsd());
        status.put("monthlyCostUsedUsd", monthlyCost);
        status.put("monthlyCostLimitUsd", quota.getMonthlyCostLimitUsd());
        status.put("recentQueue", queueRepository.findTop20ByUserIdOrderByQueuedAtDesc(userId));
        return status;
    }

    public List<AiUsageLog> getUserUsageLogs(String userId) {
        return usageRepository.findTop50ByUserIdOrderByCreatedAtDesc(userId);
    }

    public int getCurrentQueueDepth() {
        return priorityQueue.size();
    }

    public int getActiveWorkersCount() {
        return activeWorkers.get();
    }

    public SystemGovernanceConfig getConfig() {
        return configRepository.findById(SystemGovernanceConfig.SINGLETON_ID)
                .orElseGet(() -> {
                    SystemGovernanceConfig cfg = new SystemGovernanceConfig();
                    cfg.setDefaultGeminiModel(properties.getGemini().getDefaultModel());
                    return configRepository.save(cfg);
                });
    }

    public UserQuota getOrCreateUserQuota(String userId, UserRole role, SystemGovernanceConfig cfg) {
        return userQuotaRepository.findByUserId(userId).orElseGet(() -> {
            UserQuota q = new UserQuota();
            q.setUserId(userId);
            if (role == UserRole.OWNER) {
                q.setDailyRequestLimit(1000);
                q.setMonthlyRequestLimit(25000);
                q.setDailyTokenLimit(5000000L);
                q.setMonthlyTokenLimit(100000000L);
                q.setDailyCostLimitUsd(cfg.getDailySharedBudgetUsd());
                q.setMonthlyCostLimitUsd(cfg.getMonthlySharedBudgetUsd());
            } else {
                q.setDailyRequestLimit(cfg.getDefaultMemberDailyRequests());
                q.setMonthlyRequestLimit(cfg.getDefaultMemberMonthlyRequests());
                q.setDailyTokenLimit(cfg.getDefaultMemberDailyTokens());
                q.setMonthlyTokenLimit(cfg.getDefaultMemberMonthlyTokens());
                q.setDailyCostLimitUsd(cfg.getDefaultMemberDailyCostUsd());
                q.setMonthlyCostLimitUsd(cfg.getDefaultMemberMonthlyCostUsd());
            }
            return userQuotaRepository.save(q);
        });
    }

    private void cacheResponse(String userId, String cacheKeyHash, String taskType, String modelName, String responseJson) {
        try {
            AiCacheEntry entry = cacheRepository.findByUserIdAndCacheKeyHashAndExpiresAtAfter(userId, cacheKeyHash, Instant.now())
                    .orElseGet(AiCacheEntry::new);
            entry.setUserId(userId);
            entry.setCacheKeyHash(cacheKeyHash);
            entry.setTaskType(taskType);
            entry.setModelName(modelName);
            entry.setResponseJson(responseJson);
            entry.setCreatedAt(Instant.now());
            entry.setExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));
            cacheRepository.save(entry);
        } catch (Exception ignored) {
        }
    }

    private void logUsage(String userId, String requestId, String modelName, String taskType,
                          int promptTokens, int completionTokens, int totalTokens,
                          BigDecimal costUsd, boolean cached, String status, long latencyMs, String errorMessage) {
        AiUsageLog logEntry = new AiUsageLog();
        logEntry.setUserId(userId);
        logEntry.setRequestId(requestId);
        logEntry.setModelName(modelName);
        logEntry.setTaskType(taskType);
        logEntry.setPromptTokens(promptTokens);
        logEntry.setCompletionTokens(completionTokens);
        logEntry.setTotalTokens(totalTokens);
        logEntry.setEstimatedCostUsd(costUsd != null ? costUsd : BigDecimal.ZERO);
        logEntry.setCached(cached);
        logEntry.setStatus(status);
        logEntry.setLatencyMs(latencyMs);
        logEntry.setErrorMessage(errorMessage);
        usageRepository.save(logEntry);
    }

    private void markQueueDone(String reqId, String status, String reason) {
        queueRepository.findById(reqId).ifPresent(q -> {
            q.setStatus(status);
            q.setReason(reason);
            q.setCompletedAt(Instant.now());
            queueRepository.save(q);
        });
    }
}
