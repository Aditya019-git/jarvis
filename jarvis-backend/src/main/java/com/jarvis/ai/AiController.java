package com.jarvis.ai;

import com.jarvis.auth.JarvisUserPrincipal;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ai")
public class AiController {

    private final AiSchedulerService schedulerService;

    public AiController(AiSchedulerService schedulerService) {
        this.schedulerService = schedulerService;
    }

    @GetMapping("/status")
    public Map<String, Object> myStatus(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return schedulerService.getUserAiStatus(principal.getUserId(), principal.getRole());
    }

    @GetMapping("/usage/me")
    public List<AiUsageLog> myUsage(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return schedulerService.getUserUsageLogs(principal.getUserId());
    }
}
