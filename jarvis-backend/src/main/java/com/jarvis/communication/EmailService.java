package com.jarvis.communication;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jarvis.ai.AiOrchestrationService;
import com.jarvis.ai.AiSchedulerService;
import com.jarvis.application.*;
import com.jarvis.auth.UserRole;
import com.jarvis.common.ApiException;
import com.jarvis.common.AuditService;
import com.jarvis.common.EncryptionService;
import com.jarvis.common.RateLimiterService;
import com.jarvis.config.JarvisProperties;
import com.jarvis.document.Document;
import com.jarvis.document.DocumentService;
import com.jarvis.document.DocumentType;
import com.jarvis.document.DocumentVariant;
import com.jarvis.job.Job;
import com.jarvis.job.JobRepository;
import com.jarvis.profile.PersonalDetails;
import com.jarvis.profile.PersonalProfileService;
import com.jarvis.profile.ProfessionalProfile;
import com.jarvis.profile.ProfessionalProfileService;
import jakarta.activation.DataSource;
import jakarta.annotation.PreDestroy;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.util.ByteArrayDataSource;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final String GMAIL_SCOPES = "https://www.googleapis.com/auth/gmail.send https://www.googleapis.com/auth/userinfo.email";

    private final ConnectedEmailAccountRepository accountRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationSubmissionRepository submissionRepository;
    private final UserNotificationRepository notificationRepository;
    private final ApplicationService applicationService;
    private final JobRepository jobRepository;
    private final PersonalProfileService personalProfileService;
    private final ProfessionalProfileService professionalProfileService;
    private final DocumentService documentService;
    private final AiOrchestrationService aiOrchestration;
    private final EncryptionService encryptionService;
    private final RateLimiterService rateLimiter;
    private final AuditService auditService;
    private final JarvisProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient = RestClient.create();
    private final ExecutorService emailDispatchExecutor = Executors.newFixedThreadPool(4);

    // Short-lived OAuth state -> userId map (10 min expiry)
    private final Map<String, OAuthState> pendingOAuthStates = new ConcurrentHashMap<>();

    private record OAuthState(String userId, Instant expiresAt) {}
    private record EmailAttachment(String filename, String contentType, byte[] bytes) {}

    public EmailService(
            ConnectedEmailAccountRepository accountRepository,
            ApplicationRepository applicationRepository,
            ApplicationSubmissionRepository submissionRepository,
            UserNotificationRepository notificationRepository,
            ApplicationService applicationService,
            JobRepository jobRepository,
            PersonalProfileService personalProfileService,
            ProfessionalProfileService professionalProfileService,
            DocumentService documentService,
            AiOrchestrationService aiOrchestration,
            EncryptionService encryptionService,
            RateLimiterService rateLimiter,
            AuditService auditService,
            JarvisProperties properties,
            ObjectMapper objectMapper) {
        this.accountRepository = accountRepository;
        this.applicationRepository = applicationRepository;
        this.submissionRepository = submissionRepository;
        this.notificationRepository = notificationRepository;
        this.applicationService = applicationService;
        this.jobRepository = jobRepository;
        this.personalProfileService = personalProfileService;
        this.professionalProfileService = professionalProfileService;
        this.documentService = documentService;
        this.aiOrchestration = aiOrchestration;
        this.encryptionService = encryptionService;
        this.rateLimiter = rateLimiter;
        this.auditService = auditService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @PreDestroy
    public void shutdownEmailExecutor() {
        emailDispatchExecutor.shutdown();
    }

    public List<ConnectedEmailAccount> listConnectedAccounts(String userId) {
        return accountRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public Map<String, Object> buildGmailAuthorizationUrl(String userId) {
        String clientId = properties.getGmail().getClientId();
        boolean configured = clientId != null && !clientId.isBlank()
                && properties.getGmail().getClientSecret() != null
                && !properties.getGmail().getClientSecret().isBlank();

        if (!configured) {
            return Map.of(
                    "configured", false,
                    "message", "GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET are not configured on the server. Configure them in .env for Gmail OAuth2, or connect an SMTP account directly."
            );
        }

        String state = UUID.randomUUID().toString();
        pendingOAuthStates.put(state, new OAuthState(userId, Instant.now().plusSeconds(600)));

        String url = "https://accounts.google.com/o/oauth2/v2/auth"
                + "?client_id=" + enc(clientId)
                + "&redirect_uri=" + enc(properties.getGmail().getRedirectUri())
                + "&response_type=code"
                + "&scope=" + enc(GMAIL_SCOPES)
                + "&access_type=offline"
                + "&prompt=consent"
                + "&state=" + enc(state);

        return Map.of(
                "configured", true,
                "authorizationUrl", url,
                "scopes", GMAIL_SCOPES
        );
    }

    @Transactional
    public ConnectedEmailAccount handleGmailOAuthCallback(String code, String state) {
        OAuthState oauthState = pendingOAuthStates.remove(state);
        if (oauthState == null || oauthState.expiresAt().isBefore(Instant.now())) {
            throw ApiException.badRequest("Invalid or expired OAuth state parameter");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", properties.getGmail().getClientId());
        form.add("client_secret", properties.getGmail().getClientSecret());
        form.add("redirect_uri", properties.getGmail().getRedirectUri());
        form.add("grant_type", "authorization_code");

        try {
            String tokenResp = restClient.post()
                    .uri("https://oauth2.googleapis.com/token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(String.class);

            JsonNode tokenJson = objectMapper.readTree(tokenResp);
            String accessToken = tokenJson.path("access_token").asText("");
            String refreshToken = tokenJson.path("refresh_token").asText("");
            long expiresIn = tokenJson.path("expires_in").asLong(3600);

            String userInfoResp = restClient.get()
                    .uri("https://www.googleapis.com/oauth2/v2/userinfo")
                    .header("Authorization", "Bearer " + accessToken)
                    .retrieve()
                    .body(String.class);
            JsonNode userInfo = objectMapper.readTree(userInfoResp);
            String email = userInfo.path("email").asText("");
            String name = userInfo.path("name").asText(email);

            ConnectedEmailAccount acc = new ConnectedEmailAccount();
            acc.setUserId(oauthState.userId());
            acc.setProvider(EmailProvider.GMAIL_OAUTH);
            acc.setEmailAddress(email);
            acc.setDisplayName(name);
            acc.setEncryptedAccessToken(encryptionService.encrypt(accessToken));
            if (!refreshToken.isBlank()) {
                acc.setEncryptedRefreshToken(encryptionService.encrypt(refreshToken));
            }
            acc.setTokenExpiresAt(Instant.now().plusSeconds(expiresIn));
            acc.setScopes(GMAIL_SCOPES);
            acc.setStatus("CONNECTED");
            ConnectedEmailAccount saved = accountRepository.save(acc);

            auditService.record(oauthState.userId(), email, "EMAIL_ACCOUNT_CONNECTED",
                    "ConnectedEmailAccount", saved.getId(), "SUCCESS", "Gmail OAuth2 connected");
            return saved;
        } catch (Exception e) {
            throw ApiException.badRequest("Failed to complete Gmail OAuth token exchange: " + e.getMessage());
        }
    }

    @Transactional
    public ConnectedEmailAccount connectSmtpAccount(String userId, String userEmail, ConnectSmtpRequest req) {
        ConnectedEmailAccount acc = new ConnectedEmailAccount();
        acc.setUserId(userId);
        acc.setProvider(EmailProvider.SMTP);
        acc.setEmailAddress(req.emailAddress().trim());
        acc.setDisplayName(req.displayName() != null && !req.displayName().isBlank() ? req.displayName().trim() : req.emailAddress().trim());
        acc.setSmtpHost(req.smtpHost().trim());
        acc.setSmtpPort(req.smtpPort() != null ? req.smtpPort() : 587);
        acc.setSmtpUsername(req.smtpUsername() != null && !req.smtpUsername().isBlank() ? req.smtpUsername().trim() : req.emailAddress().trim());
        acc.setEncryptedSmtpPassword(encryptionService.encrypt(req.smtpPassword()));
        acc.setImapHost(deriveImapHost(req.smtpHost().trim()));
        acc.setImapPort(993);
        acc.setReplyWatchEnabled(true);
        acc.setStatus("CONNECTED");
        ConnectedEmailAccount saved = accountRepository.save(acc);

        auditService.record(userId, userEmail, "EMAIL_ACCOUNT_CONNECTED",
                "ConnectedEmailAccount", saved.getId(), "SUCCESS", "SMTP account connected (" + saved.getEmailAddress() + ")");
        return saved;
    }

    @Transactional
    public void disconnectAccount(String userId, String userEmail, String accountId) {
        ConnectedEmailAccount acc = accountRepository.findByIdAndUserId(accountId, userId)
                .orElseThrow(() -> ApiException.notFound("Connected email account not found"));
        accountRepository.delete(acc);
        auditService.record(userId, userEmail, "EMAIL_ACCOUNT_DISCONNECTED",
                "ConnectedEmailAccount", accountId, "SUCCESS", "Disconnected " + acc.getEmailAddress());
    }

    @Transactional
    public ConnectedEmailAccount setReplyWatchEnabled(String userId, String userEmail, String accountId, boolean enabled) {
        ConnectedEmailAccount acc = accountRepository.findByIdAndUserId(accountId, userId)
                .orElseThrow(() -> ApiException.notFound("Connected email account not found"));
        acc.setReplyWatchEnabled(enabled);
        if (enabled) {
            acc.setLastInboxSyncError(null);
            if ((acc.getImapHost() == null || acc.getImapHost().isBlank()) && acc.getSmtpHost() != null) {
                acc.setImapHost(deriveImapHost(acc.getSmtpHost()));
            }
        }
        acc.setUpdatedAt(Instant.now());
        ConnectedEmailAccount saved = accountRepository.save(acc);
        auditService.record(userId, userEmail, "EMAIL_REPLY_WATCH_TOGGLED",
                "ConnectedEmailAccount", accountId, "SUCCESS",
                "Reply watcher " + (enabled ? "ENABLED" : "DISABLED") + " for " + acc.getEmailAddress());
        return saved;
    }

    public String sendThreadedReplyEmail(
            ConnectedEmailAccount sender,
            String recipient,
            String subject,
            String body,
            String inReplyToMessageId) throws Exception {
        if (sender.getProvider() == EmailProvider.GMAIL_OAUTH) {
            String accessToken = ensureValidGmailAccessToken(sender);
            Session session = Session.getDefaultInstance(new Properties(), null);
            MimeMessage email = new MimeMessage(session);
            email.setFrom(new InternetAddress(sender.getEmailAddress()));
            MimeMessageHelper helper = new MimeMessageHelper(email, false, StandardCharsets.UTF_8.name());
            helper.setTo(recipient);
            helper.setSubject(subject);
            helper.setText(body, false);
            if (inReplyToMessageId != null && !inReplyToMessageId.isBlank()) {
                email.setHeader("In-Reply-To", inReplyToMessageId);
                email.setHeader("References", inReplyToMessageId);
            }
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            email.writeTo(buffer);
            String rawEncoded = Base64.getUrlEncoder().withoutPadding().encodeToString(buffer.toByteArray());
            String resp = restClient.post()
                    .uri("https://gmail.googleapis.com/gmail/v1/users/me/messages/send")
                    .header("Authorization", "Bearer " + accessToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("raw", rawEncoded))
                    .retrieve()
                    .body(String.class);
            JsonNode json = objectMapper.readTree(resp);
            return "GMAIL-" + json.path("id").asText(UUID.randomUUID().toString());
        }

        int port = sender.getSmtpPort() != null ? sender.getSmtpPort() : 587;
        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost(sender.getSmtpHost());
        mailSender.setPort(port);
        mailSender.setUsername(sender.getSmtpUsername());
        mailSender.setPassword(encryptionService.decrypt(sender.getEncryptedSmtpPassword()));

        Properties props = mailSender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", "true");
        if (port == 465) {
            props.put("mail.smtp.ssl.enable", "true");
        } else {
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
        }
        props.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
        props.put("mail.smtp.connectiontimeout", "20000");
        props.put("mail.smtp.timeout", "60000");
        props.put("mail.smtp.writetimeout", "60000");

        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
        helper.setFrom(sender.getEmailAddress());
        helper.setTo(recipient);
        helper.setSubject(subject);
        helper.setText(body, false);
        if (inReplyToMessageId != null && !inReplyToMessageId.isBlank()) {
            message.setHeader("In-Reply-To", inReplyToMessageId);
            message.setHeader("References", inReplyToMessageId);
        }
        mailSender.send(message);
        String msgId = message.getMessageID();
        return (msgId != null && !msgId.isBlank()) ? msgId : "SMTP-" + UUID.randomUUID();
    }

    public static String deriveImapHost(String smtpHost) {
        if (smtpHost == null || smtpHost.isBlank()) return "imap.gmail.com";
        String h = smtpHost.trim().toLowerCase(Locale.ROOT);
        if (h.contains("gmail.com")) return "imap.gmail.com";
        if (h.contains("office365.com") || h.contains("outlook.com")) return "outlook.office365.com";
        if (h.contains("yahoo.com")) return "imap.mail.yahoo.com";
        if (h.startsWith("smtp.")) return "imap." + h.substring(5);
        return h;
    }

    /**
     * FR-046..FR-048, BR-001..BR-004: Prepares an editable email draft without sending anything automatically.
     */
    @Transactional
    public Map<String, Object> prepareEmailDraft(String userId, String userEmail, UserRole role, PrepareEmailDraftRequest req) {
        PersonalDetails pd = personalProfileService.getOrCreatePersonalDetails(userId, userEmail, userEmail);
        ProfessionalProfile profile = professionalProfileService.getProfile(userId, req.profileId());
        Document resume = documentService.getUserDocument(userId, req.resumeDocumentId());
        List<Document> additionalDocs = resolveAdditionalDocuments(userId, resume.getId(), req.additionalDocumentIds());

        ConnectedEmailAccount senderAccount = null;
        if (req.senderEmailAccountId() != null && !req.senderEmailAccountId().isBlank()) {
            senderAccount = accountRepository.findByIdAndUserId(req.senderEmailAccountId(), userId)
                    .orElseThrow(() -> ApiException.forbidden("Selected sender email account does not belong to current user"));
        }

        Job job = null;
        if (req.jobId() != null && !req.jobId().isBlank()) {
            job = jobRepository.findByIdAndUserId(req.jobId(), userId)
                    .orElseThrow(() -> ApiException.notFound("Job record not found"));
        }

        String company = firstNonBlank(req.companyName(), job != null ? job.getCompanyName() : null, "Company");
        String jobTitle = firstNonBlank(req.jobTitle(), job != null ? job.getJobTitle() : null, profile.getRoleType());
        String jd = firstNonBlank(req.jobDescription(), job != null ? job.getJobDescription() : null, "");
        String hrName = firstNonBlank(req.hrName(), job != null ? job.getHrName() : null, null);
        String toEmail = firstNonBlank(req.toEmail(), job != null ? job.getHrEmail() : null, null);

        boolean includePortfolio = req.includePortfolio() == null || req.includePortfolio();
        List<String> extraLabels = additionalDocs.stream()
                .map(d -> d.getDocumentType().name() + ": " + d.getOriginalFilename())
                .toList();
        AiSchedulerService.AiExecutionOutcome draftOutcome = aiOrchestration.draftEmail(
                userId, role, pd, profile, company, jobTitle, jd, hrName, includePortfolio, extraLabels);

        String subject = draftOutcome.payload().path("subject").asText("Application for " + jobTitle + " – " + pd.getFullName());
        String body = draftOutcome.payload().path("body").asText("");

        Application app = new Application();
        app.setUserId(userId);
        app.setJobId(job != null ? job.getId() : null);
        app.setProfileId(profile.getId());
        app.setProfileNameSnapshot(profile.getProfileName());
        app.setResumeDocumentId(resume.getId());
        app.setAdditionalDocumentIds(serializeIdList(additionalDocs.stream().map(Document::getId).toList()));
        app.setCompanyName(company);
        app.setJobTitle(jobTitle);
        app.setJobDescriptionSnapshot(jd);
        app.setSourceType(job != null ? job.getSourceType().name() : "MANUAL");
        app.setSourceUrl(job != null ? job.getSourceUrl() : null);
        app.setCareerUrl(job != null ? job.getApplicationUrl() : null);
        app.setHrName(hrName);
        app.setHrMobile(job != null ? job.getHrMobile() : null);
        app.setHrEmail(toEmail);
        app.setApplicationMethod(ApplicationMethod.EMAIL);
        app.setSenderEmailAccountId(senderAccount != null ? senderAccount.getId() : null);
        app.setSenderEmailSnapshot(senderAccount != null ? senderAccount.getEmailAddress() : null);
        app.setStatus(ApplicationStatus.READY_FOR_REVIEW);
        app.setChannelState(ChannelState.DRAFT_PREPARED);
        app.setDraftSubject(subject);
        app.setDraftMessage(body);
        app = applicationRepository.save(app);

        DocumentVariant variant = null;
        if (req.variantDocumentId() != null && !req.variantDocumentId().isBlank()) {
            variant = documentService.getUserVariant(userId, req.variantDocumentId());
        } else if ((req.customAttachmentFilename() != null && !req.customAttachmentFilename().isBlank())
                || (req.targetMaxSizeKb() != null && req.targetMaxSizeKb() > 0)
                || req.compressAttachment()) {
            variant = documentService.createApplicationCopy(
                    userId, userEmail, resume.getId(),
                    req.customAttachmentFilename(), req.targetMaxSizeKb(), null, req.compressAttachment(), app.getId());
        }

        app.setSubmittedDocumentVariantId(variant != null ? variant.getId() : null);
        app.setSubmittedFilename(variant != null ? variant.getGeneratedFilename() : resume.getOriginalFilename());
        app = applicationRepository.save(app);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("application", app);
        result.put("aiProvider", draftOutcome.provider());
        result.put("aiModel", draftOutcome.modelName());
        result.put("cached", draftOutcome.cached());
        result.put("attachmentFilename", app.getSubmittedFilename());
        result.put("attachments", buildAttachmentMetadata(resume, variant, additionalDocs));
        result.put("variant", variant);
        result.put("requiresExplicitSendConfirmation", true);
        return result;
    }

    @Transactional
    public Application updateEmailDraft(String userId, String applicationId, UpdateEmailDraftRequest req) {
        Application app = applicationService.getOwned(userId, applicationId);
        if (app.getStatus() == ApplicationStatus.SUBMITTED || app.getStatus() == ApplicationStatus.APPLIED) {
            throw ApiException.conflict("Cannot edit draft after email has already been submitted");
        }
        if (req.toEmail() != null) app.setHrEmail(req.toEmail().trim());
        if (req.subject() != null) app.setDraftSubject(req.subject());
        if (req.body() != null) app.setDraftMessage(req.body());
        if (req.senderEmailAccountId() != null && !req.senderEmailAccountId().isBlank()) {
            ConnectedEmailAccount acc = accountRepository.findByIdAndUserId(req.senderEmailAccountId(), userId)
                    .orElseThrow(() -> ApiException.forbidden("Selected sender email account does not belong to current user"));
            app.setSenderEmailAccountId(acc.getId());
            app.setSenderEmailSnapshot(acc.getEmailAddress());
        }
        if (req.variantDocumentId() != null && !req.variantDocumentId().isBlank()) {
            DocumentVariant variant = documentService.getUserVariant(userId, req.variantDocumentId());
            app.setSubmittedDocumentVariantId(variant.getId());
            app.setSubmittedFilename(variant.getGeneratedFilename());
        }
        if (req.additionalDocumentIds() != null) {
            List<Document> extraDocs = resolveAdditionalDocuments(userId, app.getResumeDocumentId(), req.additionalDocumentIds());
            app.setAdditionalDocumentIds(serializeIdList(extraDocs.stream().map(Document::getId).toList()));
        }
        app.setStatus(ApplicationStatus.READY_FOR_REVIEW);
        app.setChannelState(ChannelState.DRAFT_PREPARED);
        app.setUpdatedAt(Instant.now());
        return applicationRepository.save(app);
    }

    /**
     * FR-049, FR-050, AC-007, AC-014:
     * Validates upfront & requires explicit user confirmation, immediately marks APPLIED / USER_CLICKED_SEND so the user
     * can move on to the next application without waiting on SMTP upload, and dispatches delivery asynchronously.
     * On confirmation -> transitions to SUBMITTED / API_CONFIRMED_SEND.
     * On delivery failure -> truthfully marks FAILED and alerts the user in Notifications & Application Status.
     */
    public Map<String, Object> confirmAndSendEmail(String userId, String userEmail, String applicationId, SendEmailConfirmRequest req) {
        rateLimiter.checkLimit("email-send:" + userId, 15, 60);
        if (!req.explicitUserConfirmation()) {
            throw ApiException.badRequest("Explicit user confirmation is required before sending any email (BR-004/FR-049).");
        }

        Application app = applicationService.getOwned(userId, applicationId);
        if (app.getApplicationMethod() != ApplicationMethod.EMAIL) {
            throw ApiException.badRequest("Application is not an EMAIL application");
        }
        if (app.getStatus() == ApplicationStatus.SUBMITTED || app.getStatus() == ApplicationStatus.APPLIED) {
            throw ApiException.conflict("This email application has already been sent or queued (duplicate submission prevented).");
        }

        String recipient = firstNonBlank(req.toEmail(), app.getHrEmail(), null);
        if (recipient == null || !recipient.matches("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")) {
            throw ApiException.badRequest("A valid recipient email address is required before sending.");
        }

        String senderId = firstNonBlank(req.senderEmailAccountId(), app.getSenderEmailAccountId(), null);
        if (senderId == null) {
            throw ApiException.badRequest("You must manually select a connected sender email account before sending (BR-003).");
        }
        ConnectedEmailAccount sender = accountRepository.findByIdAndUserId(senderId, userId)
                .orElseThrow(() -> ApiException.forbidden("Selected sender email account not owned by current user"));

        String subject = firstNonBlank(req.subject(), app.getDraftSubject(), "");
        String body = firstNonBlank(req.body(), app.getDraftMessage(), "");
        if (subject.isBlank() || body.isBlank()) {
            throw ApiException.badRequest("Email subject and body cannot be empty.");
        }

        Document sourceDoc = documentService.getUserDocument(userId, app.getResumeDocumentId());
        DocumentVariant variant = app.getSubmittedDocumentVariantId() != null
                ? documentService.getUserVariant(userId, app.getSubmittedDocumentVariantId())
                : null;
        byte[] attachmentBytes = variant != null
                ? documentService.downloadVariantBytes(userId, variant.getId())
                : documentService.downloadOriginalBytes(userId, sourceDoc.getId());
        String attachmentName = variant != null ? variant.getGeneratedFilename() : sourceDoc.getOriginalFilename();
        String attachmentMime = variant != null ? variant.getContentType() : sourceDoc.getContentType();

        List<String> effectiveExtraIds = req.additionalDocumentIds() != null
                ? req.additionalDocumentIds()
                : parseIdList(app.getAdditionalDocumentIds());
        List<Document> additionalDocs = resolveAdditionalDocuments(userId, sourceDoc.getId(), effectiveExtraIds);

        List<EmailAttachment> allAttachments = new ArrayList<>();
        allAttachments.add(new EmailAttachment(attachmentName, attachmentMime, attachmentBytes));
        for (Document extra : additionalDocs) {
            byte[] extraBytes = documentService.downloadOriginalBytes(userId, extra.getId());
            allAttachments.add(new EmailAttachment(extra.getOriginalFilename(), extra.getContentType(), extraBytes));
        }

        long totalBytes = allAttachments.stream().mapToLong(a -> a.bytes().length).sum();
        if (totalBytes > 24L * 1024L * 1024L) {
            throw ApiException.badRequest(
                    "Total attachment size (" + (totalBytes / (1024 * 1024)) + " MB) exceeds the 24 MB email limit. Try compressing your resume or attaching fewer files.");
        }

        Instant queuedAt = Instant.now();
        app.setHrEmail(recipient);
        app.setSenderEmailAccountId(sender.getId());
        app.setSenderEmailSnapshot(sender.getEmailAddress());
        app.setDraftSubject(subject);
        app.setDraftMessage(body);
        app.setSubmittedFilename(attachmentName);
        app.setAdditionalDocumentIds(serializeIdList(additionalDocs.stream().map(Document::getId).toList()));
        app.setStatus(ApplicationStatus.APPLIED);
        app.setChannelState(ChannelState.USER_CLICKED_SEND);
        app.setAppliedAt(queuedAt);
        app.setUpdatedAt(queuedAt);
        app = applicationRepository.save(app);

        ApplicationSubmission sub = new ApplicationSubmission();
        sub.setApplicationId(app.getId());
        sub.setUserId(userId);
        sub.setChannel("EMAIL_" + sender.getProvider().name());
        sub.setRecipient(recipient);
        sub.setSenderAccount(sender.getEmailAddress());
        sub.setSubject(subject);
        sub.setMessageBody(body);
        sub.setResultStatus("SENDING");
        sub = submissionRepository.save(sub);

        final String appId = app.getId();
        final String subId = sub.getId();
        emailDispatchExecutor.submit(() -> deliverEmailInBackground(
                userId, userEmail, appId, subId, sender, recipient, subject, body,
                sourceDoc, variant, additionalDocs, allAttachments));

        return Map.of(
                "status", "QUEUED",
                "channelState", app.getChannelState(),
                "attachedCount", allAttachments.size(),
                "message", "Marked as APPLIED and sending in background — you can apply to your next job immediately. Any error will update Application Status and trigger an alert.",
                "application", app,
                "submission", sub
        );
    }

    private void deliverEmailInBackground(
            String userId,
            String userEmail,
            String applicationId,
            String submissionId,
            ConnectedEmailAccount sender,
            String recipient,
            String subject,
            String body,
            Document sourceDoc,
            DocumentVariant variant,
            List<Document> additionalDocs,
            List<EmailAttachment> allAttachments) {
        try {
            String messageRef;
            if (sender.getProvider() == EmailProvider.GMAIL_OAUTH) {
                messageRef = sendViaGmailApi(sender, recipient, subject, body, allAttachments);
            } else {
                messageRef = sendViaSmtp(sender, recipient, subject, body, allAttachments);
            }

            Instant now = Instant.now();
            submissionRepository.findById(submissionId).ifPresent(sub -> {
                sub.setResultStatus("API_CONFIRMED_SEND");
                sub.setConfirmationReference(messageRef);
                sub.setConfirmedAt(now);
                submissionRepository.save(sub);
            });

            Application app = applicationRepository.findByIdAndUserId(applicationId, userId).orElse(null);
            if (app != null) {
                app.setStatus(ApplicationStatus.SUBMITTED);
                app.setChannelState(ChannelState.API_CONFIRMED_SEND);
                app.setConfirmationReference(messageRef);
                app.setAppliedAt(now);
                app.setUpdatedAt(now);
                applicationRepository.save(app);

                applicationService.recordSubmittedDocument(app, sourceDoc, variant);
                for (Document extra : additionalDocs) {
                    applicationService.recordSubmittedDocument(app, extra, null);
                }
            }

            auditService.record(userId, userEmail, "EMAIL_SENT", "Application", applicationId, "SUCCESS",
                    "Sent from " + sender.getEmailAddress() + " to " + recipient + " (" + allAttachments.size() + " file(s)) ref=" + messageRef);
        } catch (Exception ex) {
            String errMsg = ex.getMessage() != null ? ex.getMessage() : "Email delivery failed";
            log.warn("Background email send failed for application {}: {}", applicationId, errMsg);

            submissionRepository.findById(submissionId).ifPresent(sub -> {
                sub.setResultStatus("FAILED");
                sub.setErrorMessage(errMsg);
                submissionRepository.save(sub);
            });

            String roleLabel = "Application";
            String companyLabel = recipient;
            Application app = applicationRepository.findByIdAndUserId(applicationId, userId).orElse(null);
            if (app != null) {
                app.setStatus(ApplicationStatus.FAILED);
                app.setChannelState(ChannelState.FAILED);
                app.setNotes("Email send failed (" + Instant.now() + "): " + errMsg);
                app.setUpdatedAt(Instant.now());
                applicationRepository.save(app);
                if (app.getJobTitle() != null && !app.getJobTitle().isBlank()) roleLabel = app.getJobTitle();
                if (app.getCompanyName() != null && !app.getCompanyName().isBlank()) companyLabel = app.getCompanyName();
            }

            UserNotification notif = new UserNotification();
            notif.setUserId(userId);
            notif.setApplicationId(applicationId);
            notif.setNotificationType("SEND_FAILED");
            notif.setSenderEmail(recipient);
            notif.setCompanyName(companyLabel.length() > 250 ? companyLabel.substring(0, 250) : companyLabel);
            String title = "Email Send Failed — " + roleLabel + " @ " + companyLabel;
            notif.setTitle(title.length() > 295 ? title.substring(0, 292) + "..." : title);
            notif.setMessage("Could not deliver email to " + recipient + ": " + errMsg + " — Open the application to retry.");
            notif.setRead(false);
            notificationRepository.save(notif);

            auditService.record(userId, userEmail, "EMAIL_SENT", "Application", applicationId, "FAILED",
                    "Provider delivery error: " + errMsg);
        }
    }

    private String sendViaSmtp(ConnectedEmailAccount sender, String recipient, String subject, String body,
                               List<EmailAttachment> attachments) throws Exception {
        long totalBytes = attachments.stream().mapToLong(a -> a.bytes().length).sum();
        if (totalBytes > 24L * 1024L * 1024L) {
            throw new IllegalArgumentException(
                    "Total attachment size (" + (totalBytes / (1024 * 1024)) + " MB) exceeds the 24 MB SMTP email limit. Try compressing your resume or attaching fewer files.");
        }

        int port = sender.getSmtpPort() != null ? sender.getSmtpPort() : 587;
        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost(sender.getSmtpHost());
        mailSender.setPort(port);
        mailSender.setUsername(sender.getSmtpUsername());
        mailSender.setPassword(encryptionService.decrypt(sender.getEncryptedSmtpPassword()));

        Properties props = mailSender.getJavaMailProperties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.auth", "true");
        if (port == 465) {
            props.put("mail.smtp.ssl.enable", "true");
        } else {
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
        }
        props.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
        // Generous timeouts (60s) so multi-MB PDF attachments + Gmail virus scanning don't time out
        props.put("mail.smtp.connectiontimeout", "20000");
        props.put("mail.smtp.timeout", "60000");
        props.put("mail.smtp.writetimeout", "60000");

        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
        helper.setFrom(sender.getEmailAddress());
        helper.setTo(recipient);
        helper.setSubject(subject);
        helper.setText(body, false);
        for (EmailAttachment att : attachments) {
            DataSource ds = new ByteArrayDataSource(att.bytes(), att.contentType());
            helper.addAttachment(att.filename(), ds);
        }
        mailSender.send(message);
        String msgId = message.getMessageID();
        return (msgId != null && !msgId.isBlank()) ? msgId : "SMTP-" + UUID.randomUUID();
    }

    private String sendViaGmailApi(ConnectedEmailAccount sender, String recipient, String subject, String body,
                                   List<EmailAttachment> attachments) throws Exception {
        String accessToken = ensureValidGmailAccessToken(sender);

        Session session = Session.getDefaultInstance(new Properties(), null);
        MimeMessage email = new MimeMessage(session);
        email.setFrom(new InternetAddress(sender.getEmailAddress()));
        MimeMessageHelper helper = new MimeMessageHelper(email, true, StandardCharsets.UTF_8.name());
        helper.setTo(recipient);
        helper.setSubject(subject);
        helper.setText(body, false);
        for (EmailAttachment att : attachments) {
            helper.addAttachment(att.filename(), new ByteArrayDataSource(att.bytes(), att.contentType()));
        }

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        email.writeTo(buffer);
        String rawEncoded = Base64.getUrlEncoder().withoutPadding().encodeToString(buffer.toByteArray());

        String resp = restClient.post()
                .uri("https://gmail.googleapis.com/gmail/v1/users/me/messages/send")
                .header("Authorization", "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("raw", rawEncoded))
                .retrieve()
                .body(String.class);

        JsonNode json = objectMapper.readTree(resp);
        return "GMAIL-" + json.path("id").asText(UUID.randomUUID().toString());
    }

    private String ensureValidGmailAccessToken(ConnectedEmailAccount sender) throws Exception {
        if (sender.getTokenExpiresAt() != null && sender.getTokenExpiresAt().isAfter(Instant.now().plusSeconds(60))) {
            return encryptionService.decrypt(sender.getEncryptedAccessToken());
        }
        String refreshToken = encryptionService.decrypt(sender.getEncryptedRefreshToken());
        if (refreshToken == null || refreshToken.isBlank()) {
            sender.setStatus("TOKEN_EXPIRED");
            accountRepository.save(sender);
            throw new IllegalStateException("Gmail OAuth token expired; please reconnect your Gmail account.");
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", properties.getGmail().getClientId());
        form.add("client_secret", properties.getGmail().getClientSecret());
        form.add("refresh_token", refreshToken);
        form.add("grant_type", "refresh_token");

        String resp = restClient.post()
                .uri("https://oauth2.googleapis.com/token")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(String.class);
        JsonNode json = objectMapper.readTree(resp);
        String newAccess = json.path("access_token").asText("");
        long expiresIn = json.path("expires_in").asLong(3600);
        sender.setEncryptedAccessToken(encryptionService.encrypt(newAccess));
        sender.setTokenExpiresAt(Instant.now().plusSeconds(expiresIn));
        sender.setUpdatedAt(Instant.now());
        accountRepository.save(sender);
        return newAccess;
    }

    private List<Document> resolveAdditionalDocuments(String userId, String primaryResumeId, List<String> requestedIds) {
        if (requestedIds == null || requestedIds.isEmpty()) return List.of();
        Set<String> uniqueIds = new LinkedHashSet<>();
        for (String id : requestedIds) {
            if (id != null && !id.isBlank() && !id.equals(primaryResumeId)) {
                uniqueIds.add(id.trim());
            }
        }
        List<Document> docs = new ArrayList<>();
        for (String id : uniqueIds) {
            Document doc = documentService.getUserDocument(userId, id);
            if (doc.getDocumentType() == DocumentType.RESUME) {
                throw ApiException.badRequest(
                        "Only one Resume can be selected per application. Additional attachments must be Certificates, Cover Letters, Marksheets, or Other documents.");
            }
            docs.add(doc);
        }
        return docs;
    }

    private List<Map<String, Object>> buildAttachmentMetadata(Document resume, DocumentVariant variant, List<Document> additionalDocs) {
        List<Map<String, Object>> list = new ArrayList<>();
        Map<String, Object> primary = new LinkedHashMap<>();
        primary.put("id", resume.getId());
        primary.put("variantId", variant != null ? variant.getId() : null);
        primary.put("filename", variant != null ? variant.getGeneratedFilename() : resume.getOriginalFilename());
        primary.put("documentType", resume.getDocumentType().name());
        primary.put("sizeBytes", variant != null ? variant.getSizeBytes() : resume.getSizeBytes());
        primary.put("primary", true);
        primary.put("downloadPath", variant != null
                ? "/api/documents/variants/" + variant.getId() + "/download"
                : "/api/documents/" + resume.getId() + "/download");
        list.add(primary);

        for (Document doc : additionalDocs) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", doc.getId());
            item.put("variantId", null);
            item.put("filename", doc.getOriginalFilename());
            item.put("documentType", doc.getDocumentType().name());
            item.put("sizeBytes", doc.getSizeBytes());
            item.put("primary", false);
            item.put("downloadPath", "/api/documents/" + doc.getId() + "/download");
            list.add(item);
        }
        return list;
    }

    private String serializeIdList(List<String> ids) {
        if (ids == null || ids.isEmpty()) return null;
        return String.join(",", ids);
    }

    private List<String> parseIdList(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }

    private String enc(String v) {
        return URLEncoder.encode(v, StandardCharsets.UTF_8);
    }

    public record ConnectSmtpRequest(
            @NotBlank @Email String emailAddress,
            String displayName,
            @NotBlank String smtpHost,
            Integer smtpPort,
            String smtpUsername,
            @NotBlank String smtpPassword
    ) {}

    public record PrepareEmailDraftRequest(
            String jobId,
            @NotBlank String profileId,
            @NotBlank String resumeDocumentId,
            String variantDocumentId,
            List<String> additionalDocumentIds,
            String senderEmailAccountId,
            String companyName,
            String jobTitle,
            String jobDescription,
            String hrName,
            String toEmail,
            String customAttachmentFilename,
            Integer targetMaxSizeKb,
            boolean compressAttachment,
            Boolean includePortfolio
    ) {}

    public record UpdateEmailDraftRequest(
            String toEmail,
            String subject,
            String body,
            String senderEmailAccountId,
            String variantDocumentId,
            List<String> additionalDocumentIds
    ) {}

    public record SendEmailConfirmRequest(
            boolean explicitUserConfirmation,
            String senderEmailAccountId,
            String toEmail,
            String subject,
            String body,
            List<String> additionalDocumentIds
    ) {}
}
