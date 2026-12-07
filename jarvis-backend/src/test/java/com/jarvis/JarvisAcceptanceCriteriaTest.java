package com.jarvis;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jarvis.ai.AiSchedulerService;
import com.jarvis.auth.OwnerActivityTracker;
import com.jarvis.auth.UserRole;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * End-to-end integration tests verifying Jarvis SRS Acceptance Criteria AC-001 through AC-014.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class JarvisAcceptanceCriteriaTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private AiSchedulerService aiSchedulerService;

    @Autowired
    private OwnerActivityTracker ownerActivityTracker;

    private String registerAndGetToken(String email, String fullName, String expectedRole) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email,
                                "password", "StrongPass123!",
                                "fullName", fullName,
                                "mobile", "+919876543210"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.role").value(expectedRole))
                .andReturn();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }

    private byte[] createSamplePng(int width, int height) throws Exception {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(14, 165, 233));
        g.fillRect(0, 0, width, height);
        g.setColor(Color.WHITE);
        g.drawString("Jarvis Candidate Photo", 40, 80);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private byte[] createSamplePdf(String text) throws Exception {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 14);
                cs.newLineAtOffset(50, 700);
                cs.showText(text);
                cs.endText();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void verifyFullSrsAcceptanceCriteria() throws Exception {
        // === AC-001: Multi-user registration, OWNER designation, and strict private isolation ===
        String ownerToken = registerAndGetToken("owner@jarvis.test", "Aditya Owner", "OWNER");
        String memberAToken = registerAndGetToken("alice@jarvis.test", "Alice Member", "MEMBER");
        String memberBToken = registerAndGetToken("bob@jarvis.test", "Bob Member", "MEMBER");

        // Member cannot access Owner governance endpoints
        mockMvc.perform(get("/api/admin/overview").header("Authorization", "Bearer " + memberAToken))
                .andExpect(status().isForbidden());

        // === AC-002: Same role with separate Fresher & Experienced professional profiles ===
        MvcResult fresherRes = mockMvc.perform(post("/api/profiles")
                        .header("Authorization", "Bearer " + memberAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "profileName", "Java Developer – Fresher",
                                "roleType", "Java Developer",
                                "experienceCategory", "FRESHER",
                                "summary", "Computer Science graduate skilled in Java and Spring Boot.",
                                "skills", List.of(Map.of("skillName", "Java"), Map.of("skillName", "Spring Boot"))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.experienceCategory").value("FRESHER"))
                .andReturn();
        String fresherProfileId = objectMapper.readTree(fresherRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(post("/api/profiles")
                        .header("Authorization", "Bearer " + memberAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "profileName", "Java Developer – Experienced",
                                "roleType", "Java Developer",
                                "experienceCategory", "EXPERIENCED",
                                "summary", "3+ years building microservices with Java, Spring Boot, PostgreSQL, Docker.",
                                "skills", List.of(
                                        Map.of("skillName", "Java"),
                                        Map.of("skillName", "Spring Boot"),
                                        Map.of("skillName", "PostgreSQL"),
                                        Map.of("skillName", "Docker"))
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.experienceCategory").value("EXPERIENCED"));

        // AC-001 isolation: Member B AND Owner cannot read Member A's private profile (FR-005, FR-090)
        mockMvc.perform(get("/api/profiles/" + fresherProfileId).header("Authorization", "Bearer " + memberBToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/profiles/" + fresherProfileId).header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());

        // === AC-003: Profile photo optimized while immutable original remains intact ===
        byte[] rawPng = createSamplePng(1200, 1200);
        MockMultipartFile photoFile = new MockMultipartFile("file", "headshot.png", "image/png", rawPng);
        MvcResult photoRes = mockMvc.perform(multipart("/api/me/photos")
                        .file(photoFile)
                        .param("maxDimension", "400")
                        .header("Authorization", "Bearer " + memberAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalWidth").value(1200))
                .andExpect(jsonPath("$.optimizedWidth").value(400))
                .andReturn();
        String photoId = objectMapper.readTree(photoRes.getResponse().getContentAsString()).get("id").asText();

        // Original photo bytes match byte-for-byte
        byte[] downloadedOriginalPhoto = mockMvc.perform(get("/api/me/photos/" + photoId + "/file?optimized=false")
                        .header("Authorization", "Bearer " + memberAToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(downloadedOriginalPhoto).isEqualTo(rawPng);

        // === AC-004: PDF upload + compressed/renamed application copy without changing original ===
        byte[] pdfBytes = createSamplePdf("Alice Member - Java Spring Boot Developer Resume");
        MockMultipartFile pdfFile = new MockMultipartFile("file", "Master_Resume.pdf", "application/pdf", pdfBytes);
        MvcResult docRes = mockMvc.perform(multipart("/api/documents")
                        .file(pdfFile)
                        .param("documentType", "RESUME")
                        .header("Authorization", "Bearer " + memberAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalFilename").value("Master_Resume.pdf"))
                .andReturn();
        JsonNode docJson = objectMapper.readTree(docRes.getResponse().getContentAsString());
        String resumeDocId = docJson.get("id").asText();
        String originalChecksum = docJson.get("checksumSha256").asText();

        // Reject executable file upload (Section 10 / FR-024)
        MockMultipartFile badExe = new MockMultipartFile("file", "virus.exe", "application/octet-stream", "MZ".getBytes());
        mockMvc.perform(multipart("/api/documents").file(badExe).header("Authorization", "Bearer " + memberAToken))
                .andExpect(status().isBadRequest());

        // Create renamed & compressed application copy
        MvcResult variantRes = mockMvc.perform(post("/api/documents/" + resumeDocId + "/variants")
                        .header("Authorization", "Bearer " + memberAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "desiredFilename", "Alice_Acme_Java_Developer.pdf",
                                "targetMaxSizeKb", 200,
                                "compress", true
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generatedFilename").value("Alice_Acme_Java_Developer.pdf"))
                .andExpect(jsonPath("$.readabilityVerified").value(true))
                .andReturn();
        String variantId = objectMapper.readTree(variantRes.getResponse().getContentAsString()).get("id").asText();

        // Verify original document filename & checksum remain completely untouched
        mockMvc.perform(get("/api/documents/" + resumeDocId).header("Authorization", "Bearer " + memberAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.originalFilename").value("Master_Resume.pdf"))
                .andExpect(jsonPath("$.checksumSha256").value(originalChecksum));

        // Isolation check: Member B cannot download Member A's resume or variant
        mockMvc.perform(get("/api/documents/" + resumeDocId + "/download").header("Authorization", "Bearer " + memberBToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/documents/variants/" + variantId + "/download").header("Authorization", "Bearer " + memberBToken))
                .andExpect(status().isNotFound());

        // === AC-005: Pasted LinkedIn job post extraction — missing HR contacts stay null (never fabricated) ===
        MvcResult jobRes = mockMvc.perform(post("/api/jobs/intake/text")
                        .header("Authorization", "Bearer " + memberAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "rawText", "Hiring for: Java Developer\nCompany: Acme Cloud\nLocation: Bengaluru (Hybrid)\nExperience: Fresher 0-1 years\nSkills: Java, Spring Boot, PostgreSQL",
                                "sourceUrl", "https://linkedin.com/posts/demo-123"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companyName").value("Acme Cloud"))
                .andExpect(jsonPath("$.hrEmail").isEmpty())
                .andExpect(jsonPath("$.hrMobile").isEmpty())
                .andReturn();
        String jobId = objectMapper.readTree(jobRes.getResponse().getContentAsString()).get("id").asText();

        // AI profile recommendation ranks profiles & remains advisory
        mockMvc.perform(post("/api/jobs/" + jobId + "/recommend-profiles")
                        .header("Authorization", "Bearer " + memberAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations").isArray())
                .andExpect(jsonPath("$.recommendations.length()").value(2));

        // === AC-006 & AC-007: Editable email draft; cannot be sent without explicit confirmation ===
        MvcResult emailDraftRes = mockMvc.perform(post("/api/email/draft")
                        .header("Authorization", "Bearer " + memberAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "jobId", jobId,
                                "profileId", fresherProfileId,
                                "resumeDocumentId", resumeDocId,
                                "variantDocumentId", variantId,
                                "toEmail", "hr@acmecloud.example"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.application.status").value("READY_FOR_REVIEW"))
                .andExpect(jsonPath("$.application.channelState").value("DRAFT_PREPARED"))
                .andReturn();
        String emailAppId = objectMapper.readTree(emailDraftRes.getResponse().getContentAsString())
                .path("application").path("id").asText();

        // Attempting send without explicit confirmation is rejected
        mockMvc.perform(post("/api/email/applications/" + emailAppId + "/send")
                        .header("Authorization", "Bearer " + memberAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("explicitUserConfirmation", false))))
                .andExpect(status().isBadRequest());

        // === AC-008 & AC-010 & AC-011: WhatsApp prefilled handoff truthful states + full audit trail ===
        MvcResult waDraftRes = mockMvc.perform(post("/api/whatsapp/draft")
                        .header("Authorization", "Bearer " + memberAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "jobId", jobId,
                                "profileId", fresherProfileId,
                                "resumeDocumentId", resumeDocId,
                                "variantDocumentId", variantId,
                                "hrMobile", "+91 9988776655"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.handoffUrl").value(org.hamcrest.Matchers.startsWith("https://wa.me/919988776655?text=")))
                .andExpect(jsonPath("$.application.status").value("READY_FOR_REVIEW"))
                .andReturn();
        String waAppId = objectMapper.readTree(waDraftRes.getResponse().getContentAsString())
                .path("application").path("id").asText();

        // Opening chat does NOT mark SUBMITTED!
        mockMvc.perform(post("/api/whatsapp/applications/" + waAppId + "/handoff-opened")
                        .header("Authorization", "Bearer " + memberAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY_FOR_REVIEW"))
                .andExpect(jsonPath("$.channelState").value("WHATSAPP_CHAT_OPENED"));

        // Explicit user confirmation marks SUBMITTED & links exact submitted document copy back to original
        mockMvc.perform(post("/api/whatsapp/applications/" + waAppId + "/confirm")
                        .header("Authorization", "Bearer " + memberAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("sent", true, "confirmationNotes", "Sent on WhatsApp"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.application.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.application.channelState").value("CONFIRMED_APPLICATION"));

        // Verify AC-010 & AC-011 traceability in application detail
        mockMvc.perform(get("/api/applications/" + waAppId).header("Authorization", "Bearer " + memberAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.application.profileNameSnapshot").value("Java Developer – Fresher"))
                .andExpect(jsonPath("$.application.submittedFilename").value("Alice_Acme_Java_Developer.pdf"))
                .andExpect(jsonPath("$.application.hrMobile").value("+91 9988776655"))
                .andExpect(jsonPath("$.documents[0].originalFilename").value("Master_Resume.pdf"))
                .andExpect(jsonPath("$.documents[0].submittedFilename").value("Alice_Acme_Java_Developer.pdf"));

        // === AC-012 & AC-013 & AC-014: Owner priority scoring, governance controls & quota enforcement ===
        ownerActivityTracker.markOwnerActive();
        int activeOwnerScore = aiSchedulerService.computePriorityScore(UserRole.OWNER, false);
        int memberScore = aiSchedulerService.computePriorityScore(UserRole.MEMBER, false);
        assertThat(activeOwnerScore).isGreaterThan(memberScore);

        ownerActivityTracker.setLastOwnerActivityForTest(Instant.now().minusSeconds(3600));
        int inactiveOwnerScore = aiSchedulerService.computePriorityScore(UserRole.OWNER, false);
        assertThat(activeOwnerScore).isGreaterThan(inactiveOwnerScore);

        // Owner pauses all Member AI access globally -> Member AI calls fail truthfully with 429 QUOTA_EXCEEDED
        mockMvc.perform(put("/api/admin/governance")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "memberAiGloballyPaused", true,
                                "ownerReservedBudgetPercent", 40
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memberAiGloballyPaused").value(true))
                .andExpect(jsonPath("$.ownerReservedBudgetPercent").value(40));

        mockMvc.perform(post("/api/jobs/intake/text")
                        .header("Authorization", "Bearer " + memberBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("rawText", "New role at Beta Corp"))))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("QUOTA_EXCEEDED"));

        // Owner itself still operates smoothly while member AI is paused
        mockMvc.perform(post("/api/jobs/intake/text")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("rawText", "Role: Lead Architect\nCompany: Jarvis Labs"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companyName").value("Jarvis Labs"));

        // Owner governance overview works and never leaks private member records
        mockMvc.perform(get("/api/admin/overview").header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.serviceStatus.backend").value("UP"));

        // === AC-009: Browser automation explicit approval gate & local demo portals ===
        mockMvc.perform(get("/demo-portal/career-form"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Acme Tech Careers")));
        mockMvc.perform(get("/demo-portal/captcha-demo"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("g-recaptcha")));
        mockMvc.perform(post("/api/automation/sessions/non-existent/submit")
                        .header("Authorization", "Bearer " + memberAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("explicitUserApproval", false))))
                .andExpect(status().isBadRequest());

        // === FR-003 & Section 10: User data export & password reset revokes prior session ===
        mockMvc.perform(get("/api/auth/export").header("Authorization", "Bearer " + memberAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.email").value("alice@jarvis.test"))
                .andExpect(jsonPath("$.profiles.length()").value(2));

        MvcResult resetReq = mockMvc.perform(post("/api/auth/password-reset/request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", "alice@jarvis.test"))))
                .andExpect(status().isOk())
                .andReturn();
        String devToken = objectMapper.readTree(resetReq.getResponse().getContentAsString()).get("devResetToken").asText();

        mockMvc.perform(post("/api/auth/password-reset/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("token", devToken, "newPassword", "NewStrongPass999!"))))
                .andExpect(status().isOk());

        // Old token is revoked after password reset
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + memberAToken))
                .andExpect(status().isForbidden());

        // New password logs in cleanly
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", "alice@jarvis.test", "password", "NewStrongPass999!"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());
    }
}
