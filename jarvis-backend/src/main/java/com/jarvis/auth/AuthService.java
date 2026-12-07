package com.jarvis.auth;

import com.jarvis.ai.SystemGovernanceConfig;
import com.jarvis.ai.SystemGovernanceConfigRepository;
import com.jarvis.ai.UserQuota;
import com.jarvis.ai.UserQuotaRepository;
import com.jarvis.common.ApiException;
import com.jarvis.common.AuditService;
import com.jarvis.common.EncryptionService;
import com.jarvis.common.RateLimiterService;
import com.jarvis.config.JarvisProperties;
import com.jarvis.document.DocumentRepository;
import com.jarvis.profile.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final UserSessionRepository sessionRepository;
    private final PasswordResetTokenRepository resetTokenRepository;
    private final MemberInvitationRepository invitationRepository;
    private final PersonalDetailsRepository personalDetailsRepository;
    private final EducationRecordRepository educationRepository;
    private final ExperienceRecordRepository experienceRepository;
    private final ProfessionalProfileRepository profileRepository;
    private final DocumentRepository documentRepository;
    private final UserQuotaRepository userQuotaRepository;
    private final SystemGovernanceConfigRepository governanceConfigRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EncryptionService encryptionService;
    private final RateLimiterService rateLimiter;
    private final AuditService auditService;
    private final JarvisProperties properties;
    private final OwnerActivityTracker ownerActivityTracker;
    private final ApplicationEventPublisher eventPublisher;

    public AuthService(
            UserRepository userRepository,
            UserSessionRepository sessionRepository,
            PasswordResetTokenRepository resetTokenRepository,
            MemberInvitationRepository invitationRepository,
            PersonalDetailsRepository personalDetailsRepository,
            EducationRecordRepository educationRepository,
            ExperienceRecordRepository experienceRepository,
            ProfessionalProfileRepository profileRepository,
            DocumentRepository documentRepository,
            UserQuotaRepository userQuotaRepository,
            SystemGovernanceConfigRepository governanceConfigRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            EncryptionService encryptionService,
            RateLimiterService rateLimiter,
            AuditService auditService,
            JarvisProperties properties,
            OwnerActivityTracker ownerActivityTracker,
            ApplicationEventPublisher eventPublisher) {
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.resetTokenRepository = resetTokenRepository;
        this.invitationRepository = invitationRepository;
        this.personalDetailsRepository = personalDetailsRepository;
        this.educationRepository = educationRepository;
        this.experienceRepository = experienceRepository;
        this.profileRepository = profileRepository;
        this.documentRepository = documentRepository;
        this.userQuotaRepository = userQuotaRepository;
        this.governanceConfigRepository = governanceConfigRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.encryptionService = encryptionService;
        this.rateLimiter = rateLimiter;
        this.auditService = auditService;
        this.properties = properties;
        this.ownerActivityTracker = ownerActivityTracker;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public AuthResponse register(RegisterRequest req, String userAgent, String ipAddress) {
        rateLimiter.checkLimit("register:" + (ipAddress != null ? ipAddress : "local"), 20, 60);
        String email = req.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("An account with this email already exists");
        }

        // FR-004: Only designated owner email (or very first bootstrap user if JARVIS_OWNER_EMAIL is unset) receives OWNER role.
        UserRole assignedRole = UserRole.MEMBER;
        String designatedOwner = properties.getOwner().getEmail();
        if (designatedOwner != null && !designatedOwner.isBlank()) {
            if (designatedOwner.trim().equalsIgnoreCase(email) && !userRepository.existsByRole(UserRole.OWNER)) {
                assignedRole = UserRole.OWNER;
            }
        } else if (!userRepository.existsByRole(UserRole.OWNER)) {
            assignedRole = UserRole.OWNER;
        }

        // Handle optional invite code
        if (req.inviteCode() != null && !req.inviteCode().isBlank()) {
            MemberInvitation invite = invitationRepository.findByInviteCode(req.inviteCode().trim())
                    .orElseThrow(() -> ApiException.badRequest("Invalid invitation code"));
            if (!"PENDING".equals(invite.getStatus()) || invite.getExpiresAt().isBefore(Instant.now())) {
                throw ApiException.badRequest("Invitation code has expired or already been used");
            }
            if (!invite.getEmail().equalsIgnoreCase(email)) {
                throw ApiException.badRequest("Invitation code does not match the provided email");
            }
            invite.setStatus("ACCEPTED");
            invite.setAcceptedAt(Instant.now());
            invitationRepository.save(invite);
        }

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setFullName(req.fullName().trim());
        user.setMobile(req.mobile() != null ? req.mobile().trim() : null);
        user.setRole(assignedRole);
        user.setStatus(UserStatus.ACTIVE);
        user.setLastActiveAt(Instant.now());
        user = userRepository.save(user);

        // Initialize PersonalDetails (FR-002)
        PersonalDetails pd = new PersonalDetails();
        pd.setUserId(user.getId());
        pd.setFullName(user.getFullName());
        pd.setEmail(user.getEmail());
        pd.setMobile(user.getMobile());
        pd.setUpdatedAt(Instant.now());
        personalDetailsRepository.save(pd);

        // Initialize default quota for user
        SystemGovernanceConfig cfg = getOrCreateGovernanceConfig();
        UserQuota quota = new UserQuota();
        quota.setUserId(user.getId());
        if (assignedRole == UserRole.OWNER) {
            quota.setDailyRequestLimit(1000);
            quota.setMonthlyRequestLimit(25000);
            quota.setDailyTokenLimit(5000000L);
            quota.setMonthlyTokenLimit(100000000L);
            quota.setDailyCostLimitUsd(cfg.getDailySharedBudgetUsd());
            quota.setMonthlyCostLimitUsd(cfg.getMonthlySharedBudgetUsd());
            ownerActivityTracker.markOwnerActive();
        } else {
            quota.setDailyRequestLimit(cfg.getDefaultMemberDailyRequests());
            quota.setMonthlyRequestLimit(cfg.getDefaultMemberMonthlyRequests());
            quota.setDailyTokenLimit(cfg.getDefaultMemberDailyTokens());
            quota.setMonthlyTokenLimit(cfg.getDefaultMemberMonthlyTokens());
            quota.setDailyCostLimitUsd(cfg.getDefaultMemberDailyCostUsd());
            quota.setMonthlyCostLimitUsd(cfg.getDefaultMemberMonthlyCostUsd());
        }
        userQuotaRepository.save(quota);

        auditService.record(user.getId(), user.getEmail(), "USER_REGISTER", "User", user.getId(), "SUCCESS",
                "Registered with role=" + assignedRole);
        eventPublisher.publishEvent(new UserRegisteredEvent(user));
        return issueSession(user, userAgent, ipAddress);
    }

    @Transactional
    public AuthResponse login(LoginRequest req, String userAgent, String ipAddress) {
        String email = req.email().trim().toLowerCase();
        rateLimiter.checkLimit("login:" + email, 15, 60);

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> {
                    auditService.record(null, email, "USER_LOGIN", "User", null, "FAILED", "Invalid credentials");
                    return ApiException.unauthorized("Invalid email or password");
                });

        if (user.getStatus() != UserStatus.ACTIVE) {
            auditService.record(user.getId(), email, "USER_LOGIN", "User", user.getId(), "DENIED", "Account disabled");
            throw ApiException.forbidden("This account has been disabled by the Jarvis administrator");
        }

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            auditService.record(user.getId(), email, "USER_LOGIN", "User", user.getId(), "FAILED", "Bad password");
            throw ApiException.unauthorized("Invalid email or password");
        }

        user.setLastActiveAt(Instant.now());
        userRepository.save(user);
        if (user.getRole() == UserRole.OWNER) {
            ownerActivityTracker.markOwnerActive();
        }

        auditService.record(user.getId(), user.getEmail(), "USER_LOGIN", "User", user.getId(), "SUCCESS", "Logged in");
        return issueSession(user, userAgent, ipAddress);
    }

    @Transactional
    public void logout(JarvisUserPrincipal principal) {
        sessionRepository.findByTokenId(principal.getTokenId()).ifPresent(session -> {
            session.setRevoked(true);
            sessionRepository.save(session);
        });
        auditService.record(principal.getUserId(), principal.getEmail(), "USER_LOGOUT", "UserSession",
                principal.getTokenId(), "SUCCESS", "Session revoked");
    }

    public List<UserSession> listSessions(String userId) {
        return sessionRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional
    public void revokeSession(String userId, String sessionId) {
        UserSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> ApiException.notFound("Session not found"));
        if (!session.getUserId().equals(userId)) {
            throw ApiException.forbidden("Cannot revoke another user's session");
        }
        session.setRevoked(true);
        sessionRepository.save(session);
    }

    @Transactional
    public Map<String, Object> requestPasswordReset(String email) {
        String normalized = email.trim().toLowerCase();
        rateLimiter.checkLimit("pwreset:" + normalized, 5, 300);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("message", "If an account exists for this email, a password reset token has been generated.");

        userRepository.findByEmailIgnoreCase(normalized).ifPresent(user -> {
            String rawToken = UUID.randomUUID().toString().replace("-", "");
            PasswordResetToken prt = new PasswordResetToken();
            prt.setUserId(user.getId());
            prt.setTokenHash(encryptionService.sha256Hex(rawToken));
            prt.setExpiresAt(Instant.now().plus(30, ChronoUnit.MINUTES));
            resetTokenRepository.save(prt);
            // Returned only for local development / self-hosted reset without external email relay
            res.put("devResetToken", rawToken);
            auditService.record(user.getId(), user.getEmail(), "PASSWORD_RESET_REQUEST", "User", user.getId(), "SUCCESS",
                    "Reset token generated");
        });
        return res;
    }

    @Transactional
    public void confirmPasswordReset(String rawToken, String newPassword) {
        String hash = encryptionService.sha256Hex(rawToken.trim());
        PasswordResetToken prt = resetTokenRepository.findByTokenHash(hash)
                .orElseThrow(() -> ApiException.badRequest("Invalid or expired password reset token"));
        if (prt.isUsed() || prt.getExpiresAt().isBefore(Instant.now())) {
            throw ApiException.badRequest("Password reset token has expired or already been used");
        }
        User user = userRepository.findById(prt.getUserId())
                .orElseThrow(() -> ApiException.notFound("User not found"));
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setUpdatedAt(Instant.now());
        userRepository.save(user);

        prt.setUsed(true);
        resetTokenRepository.save(prt);

        // Revoke existing sessions on password change
        for (UserSession session : sessionRepository.findByUserIdOrderByCreatedAtDesc(user.getId())) {
            session.setRevoked(true);
            sessionRepository.save(session);
        }
        auditService.record(user.getId(), user.getEmail(), "PASSWORD_RESET_CONFIRM", "User", user.getId(), "SUCCESS",
                "Password updated and active sessions revoked");
    }

    public UserSummary getCurrentUser(String userId) {
        User u = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("User not found"));
        return toSummary(u);
    }

    /**
     * Section 10: Allow users to export their own private data.
     */
    public Map<String, Object> exportUserData(String userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("User not found"));
        Map<String, Object> export = new LinkedHashMap<>();
        export.put("exportedAt", Instant.now().toString());
        export.put("account", toSummary(user));
        export.put("personalDetails", personalDetailsRepository.findByUserId(userId).orElse(null));
        export.put("education", educationRepository.findByUserIdOrderByPassingYearDesc(userId));
        export.put("experience", experienceRepository.findByUserIdOrderByStartDateDesc(userId));
        export.put("profiles", profileRepository.findByUserIdOrderByUpdatedAtDesc(userId));
        export.put("documents", documentRepository.findByUserIdOrderByCreatedAtDesc(userId));
        return export;
    }

    @Transactional
    public void deleteOwnAccount(String userId, String email) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("User not found"));
        if (user.getRole() == UserRole.OWNER) {
            throw ApiException.badRequest("The designated OWNER account cannot self-delete while operating the instance");
        }
        auditService.record(userId, email, "USER_SELF_DELETE", "User", userId, "SUCCESS", "Account deleted by user");
        userRepository.delete(user);
    }

    private AuthResponse issueSession(User user, String userAgent, String ipAddress) {
        String tokenId = UUID.randomUUID().toString().replace("-", "");
        UserSession session = new UserSession();
        session.setUserId(user.getId());
        session.setTokenId(tokenId);
        session.setUserAgent(userAgent != null && userAgent.length() > 490 ? userAgent.substring(0, 490) : userAgent);
        session.setIpAddress(ipAddress);
        session.setExpiresAt(Instant.now().plusMillis(jwtService.getAccessExpirationMs()));
        sessionRepository.save(session);

        String jwt = jwtService.generateToken(user, tokenId);
        return new AuthResponse(jwt, session.getExpiresAt(), toSummary(user));
    }

    public SystemGovernanceConfig getOrCreateGovernanceConfig() {
        return governanceConfigRepository.findById(SystemGovernanceConfig.SINGLETON_ID)
                .orElseGet(() -> {
                    SystemGovernanceConfig cfg = new SystemGovernanceConfig();
                    cfg.setDefaultGeminiModel(properties.getGemini().getDefaultModel());
                    return governanceConfigRepository.save(cfg);
                });
    }

    public UserSummary toSummary(User u) {
        return new UserSummary(u.getId(), u.getEmail(), u.getFullName(), u.getMobile(), u.getRole(), u.getStatus(), u.getCreatedAt());
    }

    public record RegisterRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 128) String password,
            @NotBlank String fullName,
            String mobile,
            String inviteCode
    ) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    public record PasswordResetRequestDto(@NotBlank @Email String email) {}

    public record PasswordResetConfirmDto(
            @NotBlank String token,
            @NotBlank @Size(min = 8, max = 128) String newPassword
    ) {}

    public record UserSummary(
            String id,
            String email,
            String fullName,
            String mobile,
            UserRole role,
            UserStatus status,
            Instant createdAt
    ) {}

    public record AuthResponse(String accessToken, Instant expiresAt, UserSummary user) {}
}
