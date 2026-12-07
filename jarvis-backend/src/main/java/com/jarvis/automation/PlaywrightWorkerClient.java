package com.jarvis.automation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jarvis.common.ApiException;
import com.jarvis.config.JarvisProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Service
public class PlaywrightWorkerClient {

    private final JarvisProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public PlaywrightWorkerClient(JarvisProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeoutMs = Math.max(10, properties.getWorker().getTimeoutSeconds()) * 1000;
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(timeoutMs);
        this.restClient = RestClient.builder()
                .baseUrl(properties.getWorker().getUrl())
                .requestFactory(factory)
                .build();
    }

    public boolean isHealthy() {
        try {
            String resp = restClient.get()
                    .uri("/health")
                    .retrieve()
                    .body(String.class);
            return resp != null && resp.contains("ok");
        } catch (Exception e) {
            return false;
        }
    }

    public JsonNode inspect(String targetUrl) {
        return post("/worker/inspect", Map.of("url", targetUrl));
    }

    public JsonNode fill(String workerSessionId, Object fieldValues, Map<String, Object> fileUpload) {
        Map<String, Object> body = fileUpload != null
                ? Map.of("sessionId", workerSessionId, "values", fieldValues, "fileUpload", fileUpload)
                : Map.of("sessionId", workerSessionId, "values", fieldValues);
        return post("/worker/fill", body);
    }

    public JsonNode submit(String workerSessionId, boolean explicitUserApproval) {
        return post("/worker/submit", Map.of(
                "sessionId", workerSessionId,
                "explicitUserApproval", explicitUserApproval
        ));
    }

    public void closeSessionQuietly(String workerSessionId) {
        if (workerSessionId == null || workerSessionId.isBlank()) return;
        try {
            post("/worker/close", Map.of("sessionId", workerSessionId));
        } catch (Exception ignored) {
        }
    }

    public byte[] renderPdfFromHtml(String html) {
        JsonNode resp = post("/worker/render-pdf", Map.of("html", html, "format", "A4"));
        String b64 = resp.path("pdfBase64").asText("");
        if (b64.isBlank()) {
            throw ApiException.serviceUnavailable("Playwright worker returned empty PDF content");
        }
        return java.util.Base64.getDecoder().decode(b64);
    }

    private JsonNode post(String path, Object payload) {
        try {
            String raw = restClient.post()
                    .uri(path)
                    .header("X-Worker-Secret", properties.getWorker().getSecret())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(String.class);
            return objectMapper.readTree(raw);
        } catch (Exception e) {
            throw ApiException.serviceUnavailable(
                    "Jarvis Playwright Worker is unavailable or returned an error (" + e.getMessage() + "). "
                            + "Ensure jarvis-worker is running on " + properties.getWorker().getUrl() + ", or complete the career form manually.");
        }
    }
}
