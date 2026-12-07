package com.jarvis.common;

import com.jarvis.ai.GeminiClientService;
import com.jarvis.automation.PlaywrightWorkerClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final GeminiClientService geminiClient;
    private final PlaywrightWorkerClient workerClient;

    public HealthController(GeminiClientService geminiClient, PlaywrightWorkerClient workerClient) {
        this.geminiClient = geminiClient;
        this.workerClient = workerClient;
    }

    @GetMapping
    public Map<String, Object> health() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("product", "Jarvis");
        out.put("subtitle", "AI Job Apply Agent");
        out.put("version", "1.0.0");
        out.put("status", "UP");
        out.put("geminiMode", geminiClient.isConfigured() ? "LIVE_GEMINI_API" : "LOCAL_FALLBACK");
        out.put("playwrightWorkerUp", workerClient.isHealthy());
        out.put("timestamp", Instant.now().toString());
        return out;
    }
}
