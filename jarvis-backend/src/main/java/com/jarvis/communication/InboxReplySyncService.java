package com.jarvis.communication;

import com.fasterxml.jackson.databind.JsonNode;
import com.jarvis.ai.AiOrchestrationService;
import com.jarvis.ai.AiSchedulerService;
import com.jarvis.application.*;
import com.jarvis.auth.User;
import com.jarvis.auth.UserRepository;
import com.jarvis.auth.UserRole;
import com.jarvis.common.ApiException;
import com.jarvis.common.AuditService;
import com.jarvis.common.EncryptionService;
import com.jarvis.common.RateLimiterService;
import com.jarvis.profile.PersonalDetails;
import com.jarvis.profile.PersonalProfileService;
import com.jarvis.profile.ProfessionalProfile;
import com.jarvis.profile.ProfessionalProfileService;
import jakarta.mail.*;
import jakarta.mail.internet.InternetAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Privacy-strict Employer Email Reply Watcher & Notification Engine:
 * - Connects read-only via IMAPS (port 993) using the user's already-connected SMTP credentials.
 * - Fetches ONLY envelope/thread headers first; downloads body ONLY for emails matching a tracked Jarvis application.
 * - Classifies replies with Gemini AI, updates application status/indicators, creates notifications, and supports AI reply drafting.
 */
@Service
public class InboxReplySyncService {

    private static final Logger log = LoggerFactory.getLogger(InboxReplySyncService.class);

    private static final Set<String> GENERIC_EMAIL_DOMAINS = Set.of(
            "gmail.com", "googlemail.com", "yahoo.com", "yahoo.co.in", "outlook.com",
            "hotmail.com", "live.com", "icloud.com", "me.com", "proton.me",
            "protonmail.com", "rediffmail.com", "aol.com", "zoho.com"
    );

    private static final Set<String> KNOWN_ATS_DOMAINS = Set.of(
            "greenhouse.io", "lever.co", "myworkday.com", "workday.com", "smartrecruiters.com",
            "icims.com", "ashbyhq.com", "hackerrank.com", "codility.com", "mettl.com",
            "hirepro.in", "superset.com", "joinsuperset.com", "talview.com", "testgorilla.com",
            "bamboohr.com", "darwinbox.in", "zohorecruit.com", "keka.com", "freshteam.com"
    );

    private static final Set<String> NOISE_DOMAINS = Set.of(
            "accounts.google.com", "google.com", "youtube.com", "facebookmail.com", "instagram.com",
            "twitter.com", "x.com", "amazon.in", "amazon.com", "flipkart.com", "myntra.com",
            "swiggy.in", "zomato.com", "paytm.com", "phonepe.com", "hdfcbank.net", "hdfcbank.com",
            "icicibank.com", "sbi.co.in", "axisbank.com", "kotak.com", "github.com", "vercel.com",
            "medium.com", "quora.com", "netflix.com", "spotify.com", "uber.com", "ola.com",
            "irctc.co.in", "makemytrip.com", "bookmyshow.com", "jio.com", "airtel.in"
    );

    private static final List<String> EXTERNAL_CAREER_SUBJECT_SIGNALS = List.of(
            "interview", "shortlist", "assessment", "coding test", "online test", "aptitude",
            "offer letter", "job application", "application status", "thank you for applying",
            "received your application", "hiring", "recruiter", "talent acquisition",
            "hr round", "technical round", "screening call", "schedule a call", "next steps",
            "candidature", "selection", "onboarding", "joining", "opening for", "opportunity for",
            "job opportunity", "quick call", "resume", "position", "vacancy", "walk-in", "walkin",
            "background verification", "bgv", "round 1", "round 2",
            "java developer", "software engineer", "full stack", "fullstack", "backend developer",
            "trainee", "intern"
    );

    private static final List<String> NOISE_SUBJECT_SIGNALS = List.of(
            "otp", "one-time password", "verification code", "verify your email", "password reset",
            "security alert", "new sign-in", "invoice", "receipt", "order confirmed", "delivered",
            "shipped", "bank statement", "credit card", "upi", "debited", "credited",
            "new jobs for you", "jobs matching your", "job alert", "recommended jobs",
            "daily job digest", "weekly digest", "sale ends", "discount", "webinar", "bootcamp"
    );

    private final ConnectedEmailAccountRepository accountRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationReplyRepository replyRepository;
    private final ApplicationSubmissionRepository submissionRepository;
    private final UserNotificationRepository notificationRepository;
    private final CheckedInboxMessageRepository checkedInboxRepository;
    private final UserRepository userRepository;
    private final PersonalProfileService personalProfileService;
    private final ProfessionalProfileService professionalProfileService;
    private final AiOrchestrationService aiOrchestration;
    private final EmailService emailService;
    private final EncryptionService encryptionService;
    private final RateLimiterService rateLimiter;
    private final AuditService auditService;

    private record AccountSyncCounts(int trackedReplies, int externalAlerts) {}

    public InboxReplySyncService(
            ConnectedEmailAccountRepository accountRepository,
            ApplicationRepository applicationRepository,
            ApplicationReplyRepository replyRepository,
            ApplicationSubmissionRepository submissionRepository,
            UserNotificationRepository notificationRepository,
            CheckedInboxMessageRepository checkedInboxRepository,
            UserRepository userRepository,
            PersonalProfileService personalProfileService,
            ProfessionalProfileService professionalProfileService,
            AiOrchestrationService aiOrchestration,
            EmailService emailService,
            EncryptionService encryptionService,
            RateLimiterService rateLimiter,
            AuditService auditService) {
        this.accountRepository = accountRepository;
        this.applicationRepository = applicationRepository;
        this.replyRepository = replyRepository;
        this.submissionRepository = submissionRepository;
        this.notificationRepository = notificationRepository;
        this.checkedInboxRepository = checkedInboxRepository;
        this.userRepository = userRepository;
        this.personalProfileService = personalProfileService;
        this.professionalProfileService = professionalProfileService;
        this.aiOrchestration = aiOrchestration;
        this.emailService = emailService;
        this.encryptionService = encryptionService;
        this.rateLimiter = rateLimiter;
        this.auditService = auditService;
    }

    /**
     * Background inbox reply poll every 10 minutes for all opted-in SMTP/IMAP email accounts.
     */
    @Scheduled(fixedDelay = 600_000L, initialDelay = 120_000L)
    public void scheduledPollAllWatchedInboxes() {
        List<ConnectedEmailAccount> accounts = accountRepository.findByReplyWatchEnabledTrueAndStatus("CONNECTED");
        if (accounts.isEmpty()) return;

        Map<String, List<ConnectedEmailAccount>> byUser = new LinkedHashMap<>();
        for (ConnectedEmailAccount acc : accounts) {
            if (acc.getProvider() == EmailProvider.SMTP && acc.getEncryptedSmtpPassword() != null) {
                byUser.computeIfAbsent(acc.getUserId(), k -> new ArrayList<>()).add(acc);
            }
        }
        for (Map.Entry<String, List<ConnectedEmailAccount>> entry : byUser.entrySet()) {
            String userId = entry.getKey();
            UserRole role = userRepository.findById(userId).map(User::getRole).orElse(UserRole.MEMBER);
            List<Application> apps = applicationRepository.findByUserIdOrderByCreatedAtDesc(userId);
            for (ConnectedEmailAccount acc : entry.getValue()) {
                try {
                    syncSingleAccount(userId, role, acc, apps);
                } catch (Exception ex) {
                    log.debug("Scheduled reply sync skipped/failed for {}: {}", acc.getEmailAddress(), ex.getMessage());
                }
            }
        }
    }

    /**
     * Manual trigger from UI ("Check Replies Now") for the authenticated user.
     */
    public Map<String, Object> syncUserInboxes(String userId, UserRole role) {
        rateLimiter.checkLimit("inbox-sync:" + userId, 12, 60);
        List<ConnectedEmailAccount> accounts = accountRepository.findByUserIdOrderByCreatedAtDesc(userId);
        List<Application> apps = applicationRepository.findByUserIdOrderByCreatedAtDesc(userId);

        int totalNewReplies = 0;
        int totalExternalAlerts = 0;
        int checkedAccounts = 0;
        List<Map<String, Object>> accountSummaries = new ArrayList<>();

        for (ConnectedEmailAccount acc : accounts) {
            Map<String, Object> info = new LinkedHashMap<>();
            info.put("accountId", acc.getId());
            info.put("emailAddress", acc.getEmailAddress());
            info.put("replyWatchEnabled", acc.isReplyWatchEnabled());

            if (!acc.isReplyWatchEnabled()) {
                info.put("status", "PAUSED");
                info.put("newReplies", 0);
                info.put("externalAlerts", 0);
                accountSummaries.add(info);
                continue;
            }
            if (acc.getProvider() != EmailProvider.SMTP || acc.getEncryptedSmtpPassword() == null) {
                info.put("status", "UNSUPPORTED_PROVIDER");
                info.put("newReplies", 0);
                info.put("externalAlerts", 0);
                info.put("note", "Connect with SMTP App Password to enable IMAPS reply monitoring.");
                accountSummaries.add(info);
                continue;
            }

            checkedAccounts++;
            try {
                AccountSyncCounts counts = syncSingleAccount(userId, role, acc, apps);
                totalNewReplies += counts.trackedReplies();
                totalExternalAlerts += counts.externalAlerts();
                info.put("status", "OK");
                info.put("newReplies", counts.trackedReplies());
                info.put("externalAlerts", counts.externalAlerts());
                info.put("syncedAt", Instant.now().toString());
            } catch (Exception ex) {
                info.put("status", "ERROR");
                info.put("newReplies", 0);
                info.put("externalAlerts", 0);
                info.put("error", ex.getMessage());
            }
            accountSummaries.add(info);
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("checkedAccounts", checkedAccounts);
        res.put("newRepliesCount", totalNewReplies);
        res.put("externalAlertsCount", totalExternalAlerts);
        res.put("unreadNotifications", notificationRepository.countByUserIdAndReadFalse(userId));
        res.put("accounts", accountSummaries);
        return res;
    }

    private AccountSyncCounts syncSingleAccount(
            String userId,
            UserRole role,
            ConnectedEmailAccount acc,
            List<Application> userApps) {
        String imapHost = (acc.getImapHost() != null && !acc.getImapHost().isBlank())
                ? acc.getImapHost().trim()
                : EmailService.deriveImapHost(acc.getSmtpHost());
        int imapPort = acc.getImapPort() != null ? acc.getImapPort() : 993;
        String username = (acc.getSmtpUsername() != null && !acc.getSmtpUsername().isBlank())
                ? acc.getSmtpUsername().trim()
                : acc.getEmailAddress().trim();
        String password = encryptionService.decrypt(acc.getEncryptedSmtpPassword());

        List<Application> candidateApps = userApps.stream()
                .filter(a -> a.getStatus() != ApplicationStatus.DRAFT)
                .toList();

        Properties props = new Properties();
        props.put("mail.store.protocol", "imaps");
        props.put("mail.imaps.host", imapHost);
        props.put("mail.imaps.port", String.valueOf(imapPort));
        props.put("mail.imaps.ssl.enable", "true");
        props.put("mail.imaps.ssl.protocols", "TLSv1.2 TLSv1.3");
        props.put("mail.imaps.connectiontimeout", "15000");
        props.put("mail.imaps.timeout", "25000");

        Store store = null;
        Folder inbox = null;
        int newReplies = 0;
        int externalAlerts = 0;

        try {
            Session session = Session.getInstance(props);
            store = session.getStore("imaps");
            store.connect(imapHost, imapPort, username, password);

            inbox = store.getFolder("INBOX");
            inbox.open(Folder.READ_ONLY);

            int total = inbox.getMessageCount();
            if (total > 0) {
                int start = Math.max(1, total - 59); // Scan latest 60 inbox messages
                Message[] messages = inbox.getMessages(start, total);
                FetchProfile fp = new FetchProfile();
                fp.add(FetchProfile.Item.ENVELOPE);
                fp.add("Message-ID");
                fp.add("In-Reply-To");
                fp.add("References");
                fp.add("List-Unsubscribe");
                fp.add("Precedence");
                inbox.fetch(messages, fp);

                Instant trackedCutoff = Instant.now().minus(30, ChronoUnit.DAYS);
                Instant externalCutoff = Instant.now().minus(7, ChronoUnit.DAYS);
                String ownEmail = acc.getEmailAddress().trim().toLowerCase(Locale.ROOT);
                int externalAiChecksThisSync = 0;

                // Iterate newest first
                for (int i = messages.length - 1; i >= 0; i--) {
                    Message msg = messages[i];
                    Date receivedDate = msg.getReceivedDate() != null ? msg.getReceivedDate() : msg.getSentDate();
                    Instant receivedAt = receivedDate != null ? receivedDate.toInstant() : Instant.now();
                    if (receivedAt.isBefore(trackedCutoff)) continue;

                    Address[] fromArr = msg.getFrom();
                    if (fromArr == null || fromArr.length == 0) continue;
                    String fromEmail;
                    String fromName = null;
                    if (fromArr[0] instanceof InternetAddress ia) {
                        fromEmail = ia.getAddress() != null ? ia.getAddress().trim().toLowerCase(Locale.ROOT) : "";
                        fromName = ia.getPersonal();
                    } else {
                        fromEmail = fromArr[0].toString().trim().toLowerCase(Locale.ROOT);
                    }
                    if (fromEmail.isBlank() || fromEmail.equals(ownEmail) || fromEmail.contains("accounts.google.com")) {
                        continue;
                    }

                    String messageId = firstHeader(msg, "Message-ID");
                    if (messageId == null || messageId.isBlank()) {
                        messageId = "imap:" + acc.getId() + ":" + receivedAt.toEpochMilli() + ":" + fromEmail;
                    }
                    messageId = truncate(messageId, 490);
                    if (replyRepository.existsByUserIdAndMessageId(userId, messageId)) {
                        continue;
                    }

                    String inReplyTo = firstHeader(msg, "In-Reply-To");
                    String references = firstHeader(msg, "References");
                    String subject = msg.getSubject() != null ? msg.getSubject().trim() : "";

                    // Priority 1: Match against a tracked Jarvis application
                    Application matchedApp = findMatchingApplication(
                            candidateApps, fromEmail, subject, inReplyTo, references);
                    if (matchedApp != null) {
                        String bodyText = extractPlainText(msg);
                        persistMatchedReply(userId, role, acc, matchedApp, messageId, inReplyTo,
                                fromEmail, fromName, subject, bodyText, receivedAt);
                        markInboxChecked(userId, messageId, "TRACKED_REPLY");
                        newReplies++;
                        continue;
                    }

                    // Priority 2: External Primary Inbox company/recruiter email alert (last 7 days, capped per sync)
                    if (receivedAt.isBefore(externalCutoff) || externalAiChecksThisSync >= 10) {
                        continue;
                    }
                    if (checkedInboxRepository.existsByUserIdAndMessageId(userId, messageId)
                            || notificationRepository.existsByUserIdAndExternalMessageId(userId, messageId)) {
                        continue;
                    }

                    String listUnsub = firstHeader(msg, "List-Unsubscribe");
                    String precedence = firstHeader(msg, "Precedence");
                    if (!looksLikeExternalCompanyCareerCandidate(fromEmail, subject, listUnsub, precedence)) {
                        continue;
                    }

                    externalAiChecksThisSync++;
                    String bodyText = extractPlainText(msg);
                    boolean alerted = evaluateAndAlertExternalCompanyEmail(
                            userId, role, acc, messageId, fromEmail, fromName, subject, bodyText, receivedAt);
                    if (alerted) {
                        externalAlerts++;
                    }
                }
            }

            acc.setImapHost(imapHost);
            acc.setLastInboxSyncAt(Instant.now());
            acc.setLastInboxSyncError(null);
            accountRepository.save(acc);
            return new AccountSyncCounts(newReplies, externalAlerts);
        } catch (Exception ex) {
            String errMsg = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
            if (errMsg.toLowerCase(Locale.ROOT).contains("imap") || errMsg.toLowerCase(Locale.ROOT).contains("auth")) {
                errMsg = "IMAP sync failed for " + acc.getEmailAddress()
                        + ": ensure IMAP is enabled in Gmail Settings -> Forwarding and POP/IMAP and your App Password is valid. (" + errMsg + ")";
            }
            acc.setLastInboxSyncAt(Instant.now());
            acc.setLastInboxSyncError(errMsg);
            accountRepository.save(acc);
            throw new IllegalStateException(errMsg, ex);
        } finally {
            try { if (inbox != null && inbox.isOpen()) inbox.close(false); } catch (Exception ignored) {}
            try { if (store != null && store.isConnected()) store.close(); } catch (Exception ignored) {}
        }
    }

    private void persistMatchedReply(
            String userId,
            UserRole role,
            ConnectedEmailAccount acc,
            Application app,
            String messageId,
            String inReplyTo,
            String fromEmail,
            String fromName,
            String subject,
            String fullBody,
            Instant receivedAt) {
        AiSchedulerService.AiExecutionOutcome clsOutcome = aiOrchestration.classifyEmployerReply(
                userId, role, app.getCompanyName(), app.getJobTitle(), fromEmail, subject, fullBody);
        JsonNode p = clsOutcome.payload();

        String classification = normalizeClassification(p.path("classification").asText("OTHER"));
        String suggestedStatus = p.has("suggestedStatus") && !p.get("suggestedStatus").isNull()
                ? p.get("suggestedStatus").asText("").trim() : null;
        if (suggestedStatus != null && suggestedStatus.isBlank()) suggestedStatus = null;

        String aiSummary = p.path("summary").asText("").trim();
        String snippet = buildSnippet(fullBody);
        if (aiSummary.isBlank()) {
            aiSummary = (fromName != null && !fromName.isBlank() ? fromName : fromEmail) + " replied: " + snippet;
        }
        String actionItems = p.path("actionItems").asText("").trim();

        ApplicationReply reply = new ApplicationReply();
        reply.setApplicationId(app.getId());
        reply.setUserId(userId);
        reply.setEmailAccountId(acc.getId());
        reply.setMessageId(truncate(messageId, 490));
        reply.setInReplyTo(truncate(inReplyTo, 490));
        reply.setFromEmail(truncate(fromEmail, 315));
        reply.setFromName(truncate(fromName, 250));
        reply.setSubject(truncate(subject, 490));
        reply.setBodySnippet(snippet);
        reply.setFullBody(fullBody.length() > 16000 ? fullBody.substring(0, 16000) : fullBody);
        reply.setClassification(classification);
        reply.setAiSummary(aiSummary);
        reply.setSuggestedStatus(suggestedStatus);
        reply.setActionItems(actionItems.isBlank() ? null : actionItems);
        reply.setReceivedAt(receivedAt);
        reply.setRead(false);
        reply = replyRepository.save(reply);

        // Auto-update application status safely when employer signals Interview / Offer / Rejection
        ApplicationStatus oldStatus = app.getStatus();
        boolean statusChanged = false;
        if (("INTERVIEW".equals(classification) || "OFFER".equals(classification))
                && (oldStatus == ApplicationStatus.SUBMITTED || oldStatus == ApplicationStatus.APPLIED || oldStatus == ApplicationStatus.READY_FOR_REVIEW)) {
            app.setStatus(ApplicationStatus.INTERVIEW);
            statusChanged = true;
        } else if ("REJECTED".equals(classification)
                && (oldStatus == ApplicationStatus.SUBMITTED || oldStatus == ApplicationStatus.APPLIED || oldStatus == ApplicationStatus.INTERVIEW)) {
            app.setStatus(ApplicationStatus.REJECTED);
            statusChanged = true;
        }

        app.setHasUnreadReply(true);
        app.setLatestReplySummary(truncate(aiSummary, 480));
        app.setLastReplyAt(receivedAt);
        app.setUpdatedAt(Instant.now());
        applicationRepository.save(app);

        // Create user notification
        UserNotification notif = new UserNotification();
        notif.setUserId(userId);
        notif.setApplicationId(app.getId());
        notif.setReplyId(reply.getId());
        notif.setNotificationType(classification);
        String label = switch (classification) {
            case "INTERVIEW" -> "Interview / Assessment Reply";
            case "OFFER" -> "Offer / Selection Reply";
            case "INFO_REQUESTED" -> "HR Requested Details";
            case "REJECTED" -> "Application Update (Rejected)";
            case "ACKNOWLEDGED" -> "Application Acknowledged";
            default -> "Employer Replied";
        };
        String companyDisplay = (app.getCompanyName() != null && !app.getCompanyName().isBlank() && !"Company".equalsIgnoreCase(app.getCompanyName()))
                ? app.getCompanyName() : fromEmail;
        notif.setTitle(truncate(label + " — " + app.getJobTitle() + " @ " + companyDisplay, 295));
        StringBuilder msgText = new StringBuilder(aiSummary);
        if (statusChanged) {
            msgText.append(" [Status updated: ").append(oldStatus).append(" -> ").append(app.getStatus()).append("]");
        }
        if (actionItems != null && !actionItems.isBlank()) {
            msgText.append(" Action: ").append(actionItems);
        }
        notif.setMessage(msgText.toString());
        notif.setRead(false);
        notificationRepository.save(notif);

        auditService.record(userId, acc.getEmailAddress(), "EMPLOYER_REPLY_DETECTED",
                "Application", app.getId(), classification,
                "From=" + fromEmail + (statusChanged ? ", status " + oldStatus + "->" + app.getStatus() : ""));
    }

    private boolean looksLikeExternalCompanyCareerCandidate(
            String fromEmail, String subject, String listUnsubscribe, String precedence) {
        String domain = extractDomain(fromEmail);
        if (domain == null) return false;
        for (String noise : NOISE_DOMAINS) {
            if (domain.equals(noise) || domain.endsWith("." + noise)) return false;
        }
        String lowerSubj = (subject == null ? "" : subject).toLowerCase(Locale.ROOT);
        for (String noiseSubj : NOISE_SUBJECT_SIGNALS) {
            if (lowerSubj.contains(noiseSubj)) return false;
        }

        boolean isKnownAts = KNOWN_ATS_DOMAINS.stream()
                .anyMatch(ats -> domain.equals(ats) || domain.endsWith("." + ats));
        boolean isBulkList = (listUnsubscribe != null && !listUnsubscribe.isBlank())
                || (precedence != null && (precedence.toLowerCase(Locale.ROOT).contains("bulk")
                || precedence.toLowerCase(Locale.ROOT).contains("list")));

        // Skip newsletters / promotional blasts unless from a known ATS/assessment provider
        if (isBulkList && !isKnownAts) {
            return false;
        }

        boolean hasCareerSubject = EXTERNAL_CAREER_SUBJECT_SIGNALS.stream().anyMatch(lowerSubj::contains);
        if (isKnownAts || hasCareerSubject) {
            return true;
        }

        // Direct corporate HR / careers / recruiting email in Primary inbox (non-bulk, non-generic domain)
        String local = fromEmail.contains("@") ? fromEmail.substring(0, fromEmail.indexOf('@')) : "";
        boolean isCorporateDomain = !GENERIC_EMAIL_DOMAINS.contains(domain);
        boolean looksHrSender = local.contains("hr") || local.contains("career") || local.contains("talent")
                || local.contains("recruit") || local.contains("hiring") || local.contains("jobs")
                || local.contains("placement") || local.contains("campus");
        return isCorporateDomain && looksHrSender;
    }

    private boolean evaluateAndAlertExternalCompanyEmail(
            String userId,
            UserRole role,
            ConnectedEmailAccount acc,
            String messageId,
            String fromEmail,
            String fromName,
            String subject,
            String fullBody,
            Instant receivedAt) {
        AiSchedulerService.AiExecutionOutcome outcome = aiOrchestration.classifyExternalCompanyEmail(
                userId, role, fromEmail, fromName, subject, fullBody);
        JsonNode p = outcome.payload();
        boolean isCareer = p.path("isCareerRelated").asBoolean(false);
        if (!isCareer) {
            markInboxChecked(userId, messageId, "IGNORED_NON_CAREER");
            return false;
        }

        String classification = normalizeExternalClassification(p.path("classification").asText("RECRUITER_OUTREACH"));
        String companyName = p.path("companyName").asText("").trim();
        if (companyName.isBlank()) {
            companyName = (fromName != null && !fromName.isBlank()) ? fromName.trim() : fromEmail;
        }
        String roleTitle = p.path("roleTitle").asText("").trim();
        String summary = p.path("summary").asText("").trim();
        String snippet = buildSnippet(fullBody);
        if (summary.isBlank()) {
            summary = companyName + " sent: " + (subject != null && !subject.isBlank() ? subject : snippet);
        }
        String actionItems = p.path("actionItems").asText("").trim();

        String label = switch (classification) {
            case "INTERVIEW" -> "Company Interview Mail";
            case "ASSESSMENT" -> "Company Assessment / Test";
            case "OFFER" -> "Company Offer Mail";
            case "INFO_REQUESTED" -> "Company Requested Details";
            case "REJECTED" -> "Company Application Update";
            case "ACKNOWLEDGED" -> "Company Received Application";
            default -> "External Company Mail";
        };

        UserNotification notif = new UserNotification();
        notif.setUserId(userId);
        notif.setNotificationType(classification);
        notif.setExternalMessageId(truncate(messageId, 490));
        notif.setSenderEmail(truncate(fromEmail, 315));
        notif.setCompanyName(truncate(companyName, 250));
        notif.setActionItems(actionItems.isBlank() ? null : actionItems);
        notif.setFullSnippet(truncate(snippet, 1000));
        String title = label + " — " + companyName + (roleTitle.isBlank() ? "" : " (" + roleTitle + ")");
        notif.setTitle(truncate(title, 295));
        notif.setMessage(summary + (actionItems.isBlank() ? "" : " Action: " + actionItems));
        notif.setRead(false);
        notif.setCreatedAt(receivedAt != null ? receivedAt : Instant.now());
        notificationRepository.save(notif);

        markInboxChecked(userId, messageId, "EXTERNAL_ALERT");
        auditService.record(userId, acc.getEmailAddress(), "EXTERNAL_COMPANY_MAIL_ALERT",
                "UserNotification", notif.getId(), classification,
                "Company=" + companyName + ", from=" + fromEmail);
        return true;
    }

    private void markInboxChecked(String userId, String messageId, String outcome) {
        try {
            if (!checkedInboxRepository.existsByUserIdAndMessageId(userId, messageId)) {
                CheckedInboxMessage cim = new CheckedInboxMessage();
                cim.setUserId(userId);
                cim.setMessageId(truncate(messageId, 490));
                cim.setOutcome(outcome);
                checkedInboxRepository.save(cim);
            }
        } catch (Exception ignored) {
        }
    }

    private String normalizeExternalClassification(String raw) {
        if (raw == null) return "RECRUITER_OUTREACH";
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "INTERVIEW", "ASSESSMENT", "INFO_REQUESTED", "OFFER", "RECRUITER_OUTREACH", "REJECTED", "ACKNOWLEDGED", "OTHER" ->
                    raw.trim().toUpperCase(Locale.ROOT);
            default -> "RECRUITER_OUTREACH";
        };
    }

    public Map<String, Object> listNotifications(String userId) {
        List<UserNotification> items = notificationRepository.findTop40ByUserIdOrderByCreatedAtDesc(userId);
        long unreadCount = notificationRepository.countByUserIdAndReadFalse(userId);
        List<ConnectedEmailAccount> accounts = accountRepository.findByUserIdOrderByCreatedAtDesc(userId);
        List<Map<String, Object>> watchStatus = accounts.stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("emailAddress", a.getEmailAddress());
            m.put("provider", a.getProvider().name());
            m.put("replyWatchEnabled", a.isReplyWatchEnabled());
            m.put("lastInboxSyncAt", a.getLastInboxSyncAt());
            m.put("lastInboxSyncError", a.getLastInboxSyncError());
            return m;
        }).toList();

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("unreadCount", unreadCount);
        res.put("notifications", items);
        res.put("accounts", watchStatus);
        return res;
    }

    @Transactional
    public UserNotification markNotificationRead(String userId, String notificationId) {
        UserNotification notif = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> ApiException.notFound("Notification not found"));
        notif.setRead(true);
        notificationRepository.save(notif);

        if (notif.getReplyId() != null) {
            replyRepository.findByIdAndUserId(notif.getReplyId(), userId).ifPresent(r -> {
                r.setRead(true);
                replyRepository.save(r);
            });
        }
        if (notif.getApplicationId() != null) {
            refreshApplicationUnreadFlag(userId, notif.getApplicationId());
        }
        return notif;
    }

    @Transactional
    public Map<String, Object> markAllRead(String userId) {
        List<UserNotification> unreadNotifs = notificationRepository.findByUserIdAndReadFalseOrderByCreatedAtDesc(userId);
        for (UserNotification n : unreadNotifs) {
            n.setRead(true);
            notificationRepository.save(n);
        }
        List<ApplicationReply> unreadReplies = replyRepository.findByUserIdAndReadFalseOrderByReceivedAtDesc(userId);
        Set<String> touchedAppIds = new HashSet<>();
        for (ApplicationReply r : unreadReplies) {
            r.setRead(true);
            replyRepository.save(r);
            touchedAppIds.add(r.getApplicationId());
        }
        for (String appId : touchedAppIds) {
            refreshApplicationUnreadFlag(userId, appId);
        }
        return Map.of("markedRead", unreadNotifs.size());
    }

    @Transactional
    public ApplicationReply markReplyRead(String userId, String replyId) {
        ApplicationReply reply = replyRepository.findByIdAndUserId(replyId, userId)
                .orElseThrow(() -> ApiException.notFound("Employer reply not found"));
        reply.setRead(true);
        replyRepository.save(reply);
        for (UserNotification n : notificationRepository.findByUserIdAndReadFalseOrderByCreatedAtDesc(userId)) {
            if (replyId.equals(n.getReplyId())) {
                n.setRead(true);
                notificationRepository.save(n);
            }
        }
        refreshApplicationUnreadFlag(userId, reply.getApplicationId());
        return reply;
    }

    /**
     * AI-draft a polite follow-up reply to an employer's email (always editable before explicit user send confirmation).
     */
    public Map<String, Object> draftReplyToEmployer(
            String userId, String userEmail, UserRole role,
            String applicationId, String replyId, String userInstruction) {
        Application app = applicationRepository.findByIdAndUserId(applicationId, userId)
                .orElseThrow(() -> ApiException.notFound("Application not found"));
        ApplicationReply reply = replyRepository.findByIdAndUserId(replyId, userId)
                .orElseThrow(() -> ApiException.notFound("Employer reply not found"));
        if (!reply.getApplicationId().equals(app.getId())) {
            throw ApiException.badRequest("Reply does not belong to this application");
        }

        PersonalDetails pd = personalProfileService.getOrCreatePersonalDetails(userId, userEmail, userEmail);
        ProfessionalProfile profile = null;
        if (app.getProfileId() != null) {
            try {
                profile = professionalProfileService.getProfile(userId, app.getProfileId());
            } catch (Exception ignored) {}
        }

        AiSchedulerService.AiExecutionOutcome outcome = aiOrchestration.draftFollowUpReply(
                userId, role, pd, profile,
                app.getCompanyName(), app.getJobTitle(),
                reply.getFromName() != null ? reply.getFromName() : app.getHrName(),
                reply.getSubject(),
                reply.getFullBody() != null ? reply.getFullBody() : reply.getBodySnippet(),
                userInstruction);

        String subject = outcome.payload().path("subject").asText(
                reply.getSubject() != null && reply.getSubject().toLowerCase(Locale.ROOT).startsWith("re:")
                        ? reply.getSubject()
                        : "Re: " + (reply.getSubject() != null ? reply.getSubject() : app.getJobTitle()));
        String body = outcome.payload().path("body").asText("");

        String defaultSenderId = reply.getEmailAccountId() != null
                ? reply.getEmailAccountId()
                : app.getSenderEmailAccountId();

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("toEmail", reply.getFromEmail());
        res.put("senderEmailAccountId", defaultSenderId);
        res.put("subject", subject);
        res.put("body", body);
        res.put("inReplyTo", reply.getMessageId());
        res.put("aiProvider", outcome.provider());
        return res;
    }

    /**
     * Explicitly confirmed threaded reply back to HR (strictly requires explicitUserConfirmation = true, BR-004).
     */
    @Transactional
    public Map<String, Object> sendReplyToEmployer(
            String userId, String userEmail,
            String applicationId, String replyId, SendFollowUpReplyRequest req) {
        rateLimiter.checkLimit("email-reply-send:" + userId, 15, 60);
        if (!req.explicitUserConfirmation()) {
            throw ApiException.badRequest("Explicit user confirmation is required before sending any email reply.");
        }
        Application app = applicationRepository.findByIdAndUserId(applicationId, userId)
                .orElseThrow(() -> ApiException.notFound("Application not found"));
        ApplicationReply reply = replyRepository.findByIdAndUserId(replyId, userId)
                .orElseThrow(() -> ApiException.notFound("Employer reply not found"));
        if (!reply.getApplicationId().equals(app.getId())) {
            throw ApiException.badRequest("Reply does not belong to this application");
        }

        String senderId = (req.senderEmailAccountId() != null && !req.senderEmailAccountId().isBlank())
                ? req.senderEmailAccountId()
                : (reply.getEmailAccountId() != null ? reply.getEmailAccountId() : app.getSenderEmailAccountId());
        if (senderId == null || senderId.isBlank()) {
            throw ApiException.badRequest("Please select a connected sender email account to send this reply.");
        }
        ConnectedEmailAccount sender = accountRepository.findByIdAndUserId(senderId, userId)
                .orElseThrow(() -> ApiException.forbidden("Selected sender email account does not belong to current user"));

        String recipient = (req.toEmail() != null && !req.toEmail().isBlank()) ? req.toEmail().trim() : reply.getFromEmail();
        String subject = (req.subject() != null && !req.subject().isBlank()) ? req.subject().trim() : "Re: " + reply.getSubject();
        String body = req.body() != null ? req.body().trim() : "";
        if (body.isBlank()) {
            throw ApiException.badRequest("Reply body cannot be empty.");
        }

        ApplicationSubmission sub = new ApplicationSubmission();
        sub.setApplicationId(app.getId());
        sub.setUserId(userId);
        sub.setChannel("EMAIL_REPLY_" + sender.getProvider().name());
        sub.setRecipient(recipient);
        sub.setSenderAccount(sender.getEmailAddress());
        sub.setSubject(subject);
        sub.setMessageBody(body);

        try {
            String msgRef = emailService.sendThreadedReplyEmail(sender, recipient, subject, body, reply.getMessageId());
            Instant now = Instant.now();
            sub.setResultStatus("API_CONFIRMED_SEND");
            sub.setConfirmationReference(msgRef);
            sub.setConfirmedAt(now);
            submissionRepository.save(sub);

            reply.setRead(true);
            replyRepository.save(reply);
            refreshApplicationUnreadFlag(userId, app.getId());

            auditService.record(userId, userEmail, "EMPLOYER_REPLY_SENT", "Application", app.getId(), "SUCCESS",
                    "Reply sent from " + sender.getEmailAddress() + " to " + recipient + " ref=" + msgRef);

            return Map.of(
                    "status", "SENT",
                    "confirmationReference", msgRef,
                    "submission", sub
            );
        } catch (Exception ex) {
            String errMsg = ex.getMessage() != null ? ex.getMessage() : "Email reply delivery failed";
            sub.setResultStatus("FAILED");
            sub.setErrorMessage(errMsg);
            submissionRepository.save(sub);
            auditService.record(userId, userEmail, "EMPLOYER_REPLY_SENT", "Application", app.getId(), "FAILED",
                    errMsg);
            return Map.of(
                    "status", "FAILED",
                    "error", errMsg,
                    "submission", sub
            );
        }
    }

    private void refreshApplicationUnreadFlag(String userId, String applicationId) {
        applicationRepository.findByIdAndUserId(applicationId, userId).ifPresent(app -> {
            long remaining = replyRepository.countByApplicationIdAndUserIdAndReadFalse(applicationId, userId);
            app.setHasUnreadReply(remaining > 0);
            applicationRepository.save(app);
        });
    }

    private Application findMatchingApplication(
            List<Application> apps,
            String fromEmail,
            String subject,
            String inReplyTo,
            String references) {
        String threadHeaders = ((inReplyTo == null ? "" : inReplyTo) + " " + (references == null ? "" : references)).trim();
        String fromDomain = extractDomain(fromEmail);
        String normSubj = normalizeSubject(subject);

        // Priority 1: Exact RFC Message-ID thread match
        if (!threadHeaders.isBlank()) {
            for (Application a : apps) {
                String ref = a.getConfirmationReference();
                if (ref != null && ref.contains("@") && threadHeaders.contains(ref.trim())) {
                    return a;
                }
            }
        }

        // Priority 2: Exact HR email match
        for (Application a : apps) {
            if (a.getHrEmail() != null && a.getHrEmail().trim().equalsIgnoreCase(fromEmail)) {
                return a;
            }
        }

        // Priority 3: Same non-generic corporate email domain (e.g., another recruiter @clientservertech.com)
        if (fromDomain != null && !GENERIC_EMAIL_DOMAINS.contains(fromDomain)) {
            for (Application a : apps) {
                if (a.getHrEmail() != null && fromDomain.equals(extractDomain(a.getHrEmail()))) {
                    return a;
                }
            }
        }

        // Priority 4: Reply subject matches our sent draft subject (min 10 chars)
        if (normSubj.length() >= 10 && subject.toLowerCase(Locale.ROOT).startsWith("re:")) {
            for (Application a : apps) {
                String appSubj = normalizeSubject(a.getDraftSubject());
                if (appSubj.length() >= 10 && normSubj.equals(appSubj)) {
                    return a;
                }
            }
        }

        return null;
    }

    private String firstHeader(Message msg, String name) {
        try {
            String[] vals = msg.getHeader(name);
            return (vals != null && vals.length > 0) ? vals[0].trim() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private String extractPlainText(Part part) {
        try {
            if (part.isMimeType("text/plain")) {
                Object content = part.getContent();
                return content != null ? content.toString() : "";
            }
            if (part.isMimeType("text/html")) {
                Object content = part.getContent();
                return content != null ? stripHtml(content.toString()) : "";
            }
            if (part.isMimeType("multipart/*") && part.getContent() instanceof Multipart mp) {
                String htmlFallback = "";
                for (int i = 0; i < mp.getCount(); i++) {
                    BodyPart bp = mp.getBodyPart(i);
                    if (Part.ATTACHMENT.equalsIgnoreCase(bp.getDisposition())) continue;
                    if (bp.isMimeType("text/plain")) {
                        String text = extractPlainText(bp);
                        if (!text.isBlank()) return text;
                    } else if (bp.isMimeType("text/html") && htmlFallback.isBlank()) {
                        htmlFallback = extractPlainText(bp);
                    } else if (bp.isMimeType("multipart/*")) {
                        String nested = extractPlainText(bp);
                        if (!nested.isBlank()) return nested;
                    }
                }
                return htmlFallback;
            }
        } catch (Exception ex) {
            log.debug("Could not extract email body text: {}", ex.getMessage());
        }
        return "";
    }

    private String stripHtml(String html) {
        return html
                .replaceAll("(?is)<style[^>]*>.*?</style>", " ")
                .replaceAll("(?is)<script[^>]*>.*?</script>", " ")
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</p>", "\n")
                .replaceAll("<[^>]+>", " ")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replaceAll("[ \\t\\x0B\\f\\r]+", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private String extractDomain(String email) {
        if (email == null) return null;
        int at = email.lastIndexOf('@');
        if (at < 0 || at >= email.length() - 1) return null;
        return email.substring(at + 1).trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeSubject(String s) {
        if (s == null) return "";
        String clean = s.trim();
        while (clean.toLowerCase(Locale.ROOT).startsWith("re:") || clean.toLowerCase(Locale.ROOT).startsWith("fwd:")) {
            clean = clean.substring(clean.indexOf(':') + 1).trim();
        }
        return clean.toLowerCase(Locale.ROOT);
    }

    private String normalizeClassification(String raw) {
        if (raw == null) return "OTHER";
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "INTERVIEW", "INFO_REQUESTED", "OFFER", "REJECTED", "ACKNOWLEDGED", "OTHER" -> raw.trim().toUpperCase(Locale.ROOT);
            default -> "OTHER";
        };
    }

    private String buildSnippet(String body) {
        if (body == null || body.isBlank()) return "";
        String compact = body.replaceAll("\\s+", " ").trim();
        return compact.length() > 260 ? compact.substring(0, 260) + "..." : compact;
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() > max ? s.substring(0, max - 3) + "..." : s;
    }

    public record DraftFollowUpReplyRequest(String userInstruction) {}

    public record SendFollowUpReplyRequest(
            boolean explicitUserConfirmation,
            String senderEmailAccountId,
            String toEmail,
            String subject,
            String body
    ) {}
}
