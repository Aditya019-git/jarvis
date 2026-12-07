package com.jarvis.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jarvis.config.JarvisProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Server-side Gemini Developer API client with structured JSON output, multimodal image support,
 * bounded retries with backoff (NFR-007), and strict separation of untrusted external text (Section 10).
 */
@Service
public class GeminiClientService {

    private static final Logger log = LoggerFactory.getLogger(GeminiClientService.class);

    private final JarvisProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public GeminiClientService(JarvisProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeoutMs = Math.max(5, properties.getGemini().getTimeoutSeconds()) * 1000;
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        this.restClient = RestClient.builder()
                .baseUrl(properties.getGemini().getBaseUrl())
                .requestFactory(factory)
                .build();
    }

    public boolean isConfigured() {
        String key = properties.getGemini().getApiKey();
        return key != null && !key.isBlank();
    }

    public record GeminiCallResult(
            JsonNode jsonPayload,
            String rawText,
            String modelName,
            int promptTokens,
            int completionTokens,
            int totalTokens,
            BigDecimal estimatedCostUsd,
            long latencyMs
    ) {}

    public GeminiCallResult generateJson(String modelName, String systemInstruction, String userPrompt, byte[] imageBytes, String imageMimeType) {
        if (!isConfigured()) {
            throw new IllegalStateException("GEMINI_API_KEY is not configured on the server");
        }
        String model = (modelName != null && !modelName.isBlank()) ? modelName : properties.getGemini().getDefaultModel();
        Map<String, Object> body = new LinkedHashMap<>();

        if (systemInstruction != null && !systemInstruction.isBlank()) {
            body.put("system_instruction", Map.of("parts", List.of(Map.of("text", systemInstruction))));
        }

        List<Map<String, Object>> parts = new ArrayList<>();
        parts.add(Map.of("text", userPrompt));
        if (imageBytes != null && imageBytes.length > 0 && imageMimeType != null && !imageMimeType.isBlank()) {
            parts.add(Map.of("inline_data", Map.of(
                    "mime_type", imageMimeType,
                    "data", Base64.getEncoder().encodeToString(imageBytes)
            )));
        }
        body.put("contents", List.of(Map.of("role", "user", "parts", parts)));
        body.put("generationConfig", Map.of(
                "temperature", 0.2,
                "responseMimeType", "application/json"
        ));

        int maxAttempts = Math.max(1, properties.getGemini().getMaxRetries() + 1);
        long start = System.currentTimeMillis();
        Exception lastException = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                String responseBody = restClient.post()
                        .uri(uriBuilder -> uriBuilder
                                .path("/models/{model}:generateContent")
                                .build(model))
                        .header("x-goog-api-key", properties.getGemini().getApiKey())
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(String.class);

                long latency = System.currentTimeMillis() - start;
                JsonNode root = objectMapper.readTree(responseBody);
                String text = root.path("candidates").path(0).path("content").path("parts").path(0).path("text").asText("");
                if (text.isBlank()) {
                    throw new IllegalStateException("Gemini returned empty response content");
                }
                String cleaned = stripMarkdownFences(text);
                JsonNode parsedJson = objectMapper.readTree(cleaned);

                JsonNode usage = root.path("usageMetadata");
                int promptTokens = usage.path("promptTokenCount").asInt(0);
                int completionTokens = usage.path("candidatesTokenCount").asInt(0);
                int totalTokens = usage.path("totalTokenCount").asInt(promptTokens + completionTokens);
                BigDecimal cost = estimateCostUsd(model, promptTokens, completionTokens);

                return new GeminiCallResult(parsedJson, cleaned, model, promptTokens, completionTokens, totalTokens, cost, latency);
            } catch (HttpClientErrorException.TooManyRequests | HttpServerErrorException | ResourceAccessException ex) {
                lastException = ex;
                log.warn("Transient Gemini error on attempt {}/{}: {}", attempt, maxAttempts, ex.getMessage());
                if (attempt < maxAttempts) {
                    try {
                        Thread.sleep(600L * attempt);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            } catch (Exception ex) {
                lastException = ex;
                log.warn("Gemini call failed on attempt {}/{}: {}", attempt, maxAttempts, ex.getMessage());
                break;
            }
        }
        throw new IllegalStateException("Gemini API request failed: " + (lastException != null ? lastException.getMessage() : "unknown error"), lastException);
    }

    public BigDecimal estimateCostUsd(String model, int promptTokens, int completionTokens) {
        // Conservative per-1M-token USD estimates for cost governance tracking
        double inputPerMillion = model != null && model.contains("pro") ? 1.25 : 0.15;
        double outputPerMillion = model != null && model.contains("pro") ? 5.00 : 0.60;
        double usd = (promptTokens / 1_000_000.0) * inputPerMillion + (completionTokens / 1_000_000.0) * outputPerMillion;
        return BigDecimal.valueOf(usd).setScale(6, RoundingMode.HALF_UP);
    }

    private String stripMarkdownFences(String text) {
        String s = text.trim();
        if (s.startsWith("```json")) {
            s = s.substring(7).trim();
        } else if (s.startsWith("```")) {
            s = s.substring(3).trim();
        }
        if (s.endsWith("```")) {
            s = s.substring(0, s.length() - 3).trim();
        }
        return s.trim();
    }
}
