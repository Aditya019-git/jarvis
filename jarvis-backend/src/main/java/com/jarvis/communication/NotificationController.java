package com.jarvis.communication;

import com.jarvis.application.ApplicationReply;
import com.jarvis.auth.JarvisUserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final InboxReplySyncService replySyncService;

    public NotificationController(InboxReplySyncService replySyncService) {
        this.replySyncService = replySyncService;
    }

    @GetMapping
    public Map<String, Object> list(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return replySyncService.listNotifications(principal.getUserId());
    }

    @PostMapping("/sync-replies")
    public Map<String, Object> syncReplies(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return replySyncService.syncUserInboxes(principal.getUserId(), principal.getRole());
    }

    @PatchMapping("/{id}/read")
    public UserNotification markRead(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        return replySyncService.markNotificationRead(principal.getUserId(), id);
    }

    @PostMapping("/read-all")
    public Map<String, Object> markAllRead(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return replySyncService.markAllRead(principal.getUserId());
    }

    @PatchMapping("/replies/{replyId}/read")
    public ApplicationReply markReplyRead(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String replyId) {
        return replySyncService.markReplyRead(principal.getUserId(), replyId);
    }

    @PostMapping("/applications/{applicationId}/replies/{replyId}/draft-reply")
    public Map<String, Object> draftReply(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String applicationId,
            @PathVariable String replyId,
            @RequestBody(required = false) InboxReplySyncService.DraftFollowUpReplyRequest req) {
        String instruction = req != null ? req.userInstruction() : null;
        return replySyncService.draftReplyToEmployer(
                principal.getUserId(), principal.getEmail(), principal.getRole(),
                applicationId, replyId, instruction);
    }

    @PostMapping("/applications/{applicationId}/replies/{replyId}/send-reply")
    public Map<String, Object> sendReply(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String applicationId,
            @PathVariable String replyId,
            @RequestBody InboxReplySyncService.SendFollowUpReplyRequest req) {
        return replySyncService.sendReplyToEmployer(
                principal.getUserId(), principal.getEmail(),
                applicationId, replyId, req);
    }
}
