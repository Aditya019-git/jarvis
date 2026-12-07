package com.jarvis.admin;

import com.jarvis.ai.SystemGovernanceConfig;
import com.jarvis.ai.UserQuota;
import com.jarvis.auth.JarvisUserPrincipal;
import com.jarvis.auth.MemberInvitation;
import com.jarvis.auth.User;
import com.jarvis.auth.UserStatus;
import com.jarvis.common.AuditLog;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('OWNER')")
public class OwnerAdminController {

    private final OwnerAdminService adminService;

    public OwnerAdminController(OwnerAdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/overview")
    public Map<String, Object> overview() {
        return adminService.getGovernanceOverview();
    }

    @GetMapping("/members")
    public List<Map<String, Object>> members() {
        return adminService.listMembers();
    }

    @PostMapping("/invitations")
    public MemberInvitation invite(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @Valid @RequestBody OwnerAdminService.InviteMemberRequest req) {
        return adminService.inviteMember(principal.getUserId(), principal.getEmail(), req);
    }

    @GetMapping("/invitations")
    public List<MemberInvitation> invitations() {
        return adminService.listInvitations();
    }

    @PatchMapping("/members/{userId}/status")
    public User setStatus(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String userId,
            @RequestParam UserStatus status) {
        return adminService.setMemberStatus(principal.getUserId(), principal.getEmail(), userId, status);
    }

    @DeleteMapping("/members/{userId}")
    public Map<String, String> removeMember(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String userId) {
        adminService.removeMember(principal.getUserId(), principal.getEmail(), userId);
        return Map.of("status", "removed");
    }

    @PutMapping("/governance")
    public SystemGovernanceConfig updateConfig(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @RequestBody OwnerAdminService.UpdateGovernanceConfigRequest req) {
        return adminService.updateConfig(principal.getUserId(), principal.getEmail(), req);
    }

    @PutMapping("/members/{userId}/quota")
    public UserQuota updateMemberQuota(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String userId,
            @RequestBody OwnerAdminService.UpdateMemberQuotaRequest req) {
        return adminService.updateMemberQuota(principal.getUserId(), principal.getEmail(), userId, req);
    }

    @GetMapping("/audit-logs")
    public List<AuditLog> auditLogs() {
        return adminService.recentAuditLogs();
    }
}
