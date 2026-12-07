package com.jarvis.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "jarvis")
public class JarvisProperties {

    private String appName = "Jarvis";
    private String frontendUrl = "http://localhost:5173";
    private Owner owner = new Owner();
    private Security security = new Security();
    private Storage storage = new Storage();
    private Gemini gemini = new Gemini();
    private Gmail gmail = new Gmail();
    private WhatsApp whatsapp = new WhatsApp();
    private Worker worker = new Worker();

    public static class Owner {
        private String email = "";
        public String getEmail() { return email; }
        public void setEmail(String email) { this.email = email; }
    }

    public static class Security {
        private String jwtSecret;
        private long accessTokenExpirationMs = 86400000L;
        private long refreshTokenExpirationMs = 604800000L;
        private String encryptionKey;
        public String getJwtSecret() { return jwtSecret; }
        public void setJwtSecret(String jwtSecret) { this.jwtSecret = jwtSecret; }
        public long getAccessTokenExpirationMs() { return accessTokenExpirationMs; }
        public void setAccessTokenExpirationMs(long accessTokenExpirationMs) { this.accessTokenExpirationMs = accessTokenExpirationMs; }
        public long getRefreshTokenExpirationMs() { return refreshTokenExpirationMs; }
        public void setRefreshTokenExpirationMs(long refreshTokenExpirationMs) { this.refreshTokenExpirationMs = refreshTokenExpirationMs; }
        public String getEncryptionKey() { return encryptionKey; }
        public void setEncryptionKey(String encryptionKey) { this.encryptionKey = encryptionKey; }
    }

    public static class Storage {
        private String root = "./storage";
        private long maxUploadBytes = 15728640L;
        public String getRoot() { return root; }
        public void setRoot(String root) { this.root = root; }
        public long getMaxUploadBytes() { return maxUploadBytes; }
        public void setMaxUploadBytes(long maxUploadBytes) { this.maxUploadBytes = maxUploadBytes; }
    }

    public static class Gemini {
        private String apiKey = "";
        private String defaultModel = "gemini-3.5-flash-lite";
        private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";
        private int timeoutSeconds = 45;
        private int maxRetries = 2;
        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getDefaultModel() { return defaultModel; }
        public void setDefaultModel(String defaultModel) { this.defaultModel = defaultModel; }
        public String getBaseUrl() { return baseUrl; }
        public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
        public int getTimeoutSeconds() { return timeoutSeconds; }
        public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
        public int getMaxRetries() { return maxRetries; }
        public void setMaxRetries(int maxRetries) { this.maxRetries = maxRetries; }
    }

    public static class Gmail {
        private String clientId = "";
        private String clientSecret = "";
        private String redirectUri = "http://localhost:8080/api/email/accounts/gmail/callback";
        public String getClientId() { return clientId; }
        public void setClientId(String clientId) { this.clientId = clientId; }
        public String getClientSecret() { return clientSecret; }
        public void setClientSecret(String clientSecret) { this.clientSecret = clientSecret; }
        public String getRedirectUri() { return redirectUri; }
        public void setRedirectUri(String redirectUri) { this.redirectUri = redirectUri; }
    }

    public static class WhatsApp {
        private String businessToken = "";
        private String phoneNumberId = "";
        public String getBusinessToken() { return businessToken; }
        public void setBusinessToken(String businessToken) { this.businessToken = businessToken; }
        public String getPhoneNumberId() { return phoneNumberId; }
        public void setPhoneNumberId(String phoneNumberId) { this.phoneNumberId = phoneNumberId; }
    }

    public static class Worker {
        private String url = "http://localhost:8090";
        private String secret = "jarvis-internal-worker-secret-change-me";
        private int timeoutSeconds = 60;
        public String getUrl() { return url; }
        public void setUrl(String url) {
            if (url == null || url.isBlank()) {
                this.url = "http://localhost:8090";
                return;
            }
            String clean = url.trim().replaceAll("/+$", "");
            if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
                clean = "http://" + clean;
            }
            this.url = clean;
        }
        public String getSecret() { return secret; }
        public void setSecret(String secret) { this.secret = secret; }
        public int getTimeoutSeconds() { return timeoutSeconds; }
        public void setTimeoutSeconds(int timeoutSeconds) { this.timeoutSeconds = timeoutSeconds; }
    }

    public String getAppName() { return appName; }
    public void setAppName(String appName) { this.appName = appName; }
    public String getFrontendUrl() { return frontendUrl; }
    public void setFrontendUrl(String frontendUrl) { this.frontendUrl = frontendUrl; }
    public Owner getOwner() { return owner; }
    public void setOwner(Owner owner) { this.owner = owner; }
    public Security getSecurity() { return security; }
    public void setSecurity(Security security) { this.security = security; }
    public Storage getStorage() { return storage; }
    public void setStorage(Storage storage) { this.storage = storage; }
    public Gemini getGemini() { return gemini; }
    public void setGemini(Gemini gemini) { this.gemini = gemini; }
    public Gmail getGmail() { return gmail; }
    public void setGmail(Gmail gmail) { this.gmail = gmail; }
    public WhatsApp getWhatsapp() { return whatsapp; }
    public void setWhatsapp(WhatsApp whatsapp) { this.whatsapp = whatsapp; }
    public Worker getWorker() { return worker; }
    public void setWorker(Worker worker) { this.worker = worker; }
}
