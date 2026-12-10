package com.jarvis.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.jarvis.profile.*;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic local fallback engine when GEMINI_API_KEY is not configured or provider is unreachable (FR-044, Appendix B).
 * Strictly obeys FR-037 & BR-010: never fabricates missing recruiter details, marks, skills, or experience.
 */
@Service
public class LocalFallbackAiService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("[a-zA-Z0-9._%+\\-]+@[a-zA-Z0-9.\\-]+\\.[a-zA-Z]{2,}");
    private static final Pattern PHONE_PATTERN = Pattern.compile("(?:\\+?\\d{1,3}[\\s\\-]?)?(?:\\(?\\d{3,5}\\)?[\\s\\-]?){1,2}\\d{4,6}");
    private static final Pattern URL_PATTERN = Pattern.compile("https?://[^\\s<>\"'\\)]+");

    private static final List<String> KNOWN_SKILLS = List.of(
            "Java", "Spring Boot", "Spring", "React", "TypeScript", "JavaScript", "PostgreSQL", "MySQL", "MongoDB",
            "Python", "Docker", "Kubernetes", "AWS", "Azure", "GCP", "Microservices", "REST API", "GraphQL",
            "Git", "Node.js", "Angular", "Next.js", "Tailwind", "SQL", "Hibernate", "JPA", "Redis", "Kafka",
            "Playwright", "Selenium", "CI/CD", "Linux", "C++", "C#", ".NET", "Go", "Rust", "Machine Learning", "AI"
    );

    private final ObjectMapper objectMapper;

    public LocalFallbackAiService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public JsonNode extractJobFromText(String rawText, String providedUrl) {
        String text = rawText == null ? "" : rawText;
        ObjectNode out = objectMapper.createObjectNode();

        String email = firstMatch(EMAIL_PATTERN, text);
        String mobile = extractValidPhone(text);
        String url = (providedUrl != null && !providedUrl.isBlank()) ? providedUrl : firstMatch(URL_PATTERN, text);

        String company = extractLabeledLine(text, List.of("company", "organization", "hiring at", "at "));
        String title = extractLabeledLine(text, List.of("role", "position", "job title", "hiring for", "opening for", "title"));
        String location = extractLabeledLine(text, List.of("location", "city", "work location"));
        String experience = extractLabeledLine(text, List.of("experience", "exp"));
        String hrName = extractLabeledLine(text, List.of("hr name", "recruiter", "contact person", "reach out to"));

        if (title == null) {
            for (String line : text.split("\\r?\\n")) {
                String t = line.trim();
                if (t.length() >= 4 && t.length() <= 90 && !t.startsWith("http")) {
                    title = t;
                    break;
                }
            }
        }

        List<String> matchedSkills = new ArrayList<>();
        String lower = text.toLowerCase(Locale.ROOT);
        for (String skill : KNOWN_SKILLS) {
            if (lower.contains(skill.toLowerCase(Locale.ROOT))) {
                matchedSkills.add(skill);
            }
        }

        putNullable(out, "companyName", company);
        putNullable(out, "jobTitle", title);
        putNullable(out, "location", location);
        putNullable(out, "workMode", detectWorkMode(lower));
        putNullable(out, "experienceRequired", experience);
        putNullable(out, "salaryRange", null);
        putNullable(out, "jobDescription", text.isBlank() ? null : text.trim());
        putNullable(out, "hrName", hrName);
        putNullable(out, "hrMobile", mobile);
        putNullable(out, "hrEmail", email);
        putNullable(out, "applicationUrl", url);

        ArrayNode skillsArr = out.putArray("skillsRequired");
        matchedSkills.forEach(skillsArr::add);

        ArrayNode warnings = out.putArray("warnings");
        warnings.add("Extracted using Jarvis Local Heuristic Fallback (configure GEMINI_API_KEY for full Gemini AI extraction). Missing fields were left blank and never fabricated.");
        return out;
    }

    public JsonNode extractJobFromScreenshotFallback(String filename) {
        ObjectNode out = objectMapper.createObjectNode();
        out.putNull("companyName");
        out.putNull("jobTitle");
        out.putNull("location");
        out.putNull("workMode");
        out.putNull("experienceRequired");
        out.putNull("salaryRange");
        out.putNull("jobDescription");
        out.putNull("hrName");
        out.putNull("hrMobile");
        out.putNull("hrEmail");
        out.putNull("applicationUrl");
        out.putArray("skillsRequired");
        ArrayNode warnings = out.putArray("warnings");
        warnings.add("Screenshot '" + filename + "' was saved safely, but GEMINI_API_KEY is not configured for image OCR/Vision extraction. Please review and enter or paste the job details manually.");
        return out;
    }

    public JsonNode recommendProfiles(String jobTitle, String jobDescription, List<String> requiredSkills, String expReq, List<ProfessionalProfile> profiles) {
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode recs = root.putArray("recommendations");

        String jdLower = ((jobTitle == null ? "" : jobTitle) + " " + (jobDescription == null ? "" : jobDescription) + " " + String.join(" ", requiredSkills)).toLowerCase(Locale.ROOT);
        boolean prefersFresher = (expReq != null && (expReq.toLowerCase(Locale.ROOT).contains("fresher") || expReq.contains("0-1") || expReq.contains("0 ")))
                || jdLower.contains("fresher") || jdLower.contains("intern") || jdLower.contains("entry level");

        List<ObjectNode> scored = new ArrayList<>();
        for (ProfessionalProfile profile : profiles) {
            List<String> matched = new ArrayList<>();
            List<String> missing = new ArrayList<>();
            Set<String> profileSkillSet = new HashSet<>();
            for (ProfileSkill s : profile.getSkills()) {
                profileSkillSet.add(s.getSkillName().toLowerCase(Locale.ROOT));
            }
            for (String reqSkill : requiredSkills) {
                if (profileSkillSet.contains(reqSkill.toLowerCase(Locale.ROOT))
                        || (profile.getSummary() != null && profile.getSummary().toLowerCase(Locale.ROOT).contains(reqSkill.toLowerCase(Locale.ROOT)))) {
                    matched.add(reqSkill);
                } else {
                    missing.add(reqSkill);
                }
            }

            int score = 35;
            if (!requiredSkills.isEmpty()) {
                score += (int) Math.round(45.0 * matched.size() / requiredSkills.size());
            } else {
                score += 20;
            }
            if (jobTitle != null && profile.getRoleType() != null) {
                for (String token : profile.getRoleType().toLowerCase(Locale.ROOT).split("\\s+")) {
                    if (token.length() > 2 && jobTitle.toLowerCase(Locale.ROOT).contains(token)) {
                        score += 10;
                        break;
                    }
                }
            }
            if (prefersFresher && profile.getExperienceCategory() == ExperienceCategory.FRESHER) {
                score += 10;
            } else if (!prefersFresher && profile.getExperienceCategory() == ExperienceCategory.EXPERIENCED) {
                score += 10;
            }
            score = Math.min(98, Math.max(10, score));

            ObjectNode item = objectMapper.createObjectNode();
            item.put("profileId", profile.getId());
            item.put("profileName", profile.getProfileName());
            item.put("experienceCategory", profile.getExperienceCategory().name());
            item.put("matchScore", score);
            ArrayNode mArr = item.putArray("matchedSkills");
            matched.forEach(mArr::add);
            ArrayNode missArr = item.putArray("missingSkills");
            missing.forEach(missArr::add);
            item.put("explanation", String.format(
                    "Matched %d/%d required skills under %s (%s). Final profile selection remains yours.",
                    matched.size(), requiredSkills.size(), profile.getProfileName(), profile.getExperienceCategory()));
            scored.add(item);
        }

        scored.sort((a, b) -> Integer.compare(b.get("matchScore").asInt(), a.get("matchScore").asInt()));
        scored.forEach(recs::add);
        return root;
    }

    public JsonNode draftEmail(PersonalDetails pd, ProfessionalProfile profile, String company, String role, String hrName, boolean includePortfolio) {
        ObjectNode out = objectMapper.createObjectNode();
        String greeting = (hrName != null && !hrName.isBlank()) ? "Dear " + hrName + "," : "Dear Hiring Team,";
        String roleText = (role != null && !role.isBlank()) ? role : profile.getRoleType();
        String compText = (company != null && !company.isBlank()) ? company : "your organization";
        List<String> topSkills = profile.getSkills().stream().map(ProfileSkill::getSkillName).limit(6).toList();
        String skillsLine = topSkills.isEmpty() ? "" : "\n\nMy core skills relevant to this position include " + String.join(", ", topSkills) + ".";
        String summaryLine = (profile.getSummary() != null && !profile.getSummary().isBlank()) ? "\n\n" + profile.getSummary().trim() : "";

        String contactEmail = firstNonBlank(profile.getContactEmail(), pd.getEmail());
        String linkedin = firstNonBlank(profile.getLinkedinUrl(), pd.getLinkedinUrl());
        String portfolio = includePortfolio ? firstNonBlank(profile.getPortfolioUrl()) : null;

        out.put("subject", "Application for " + roleText + " – " + pd.getFullName());
        out.put("body", greeting
                + "\n\nI am writing to express my interest in the " + roleText + " opportunity at " + compText + "."
                + summaryLine
                + skillsLine
                + "\n\nI have attached my resume for your review and would welcome the opportunity to discuss how my background aligns with your team's needs."
                + "\n\nBest regards,\n" + pd.getFullName()
                + (pd.getMobile() != null && !pd.getMobile().isBlank() ? "\nPhone: " + pd.getMobile() : "")
                + (contactEmail != null ? "\nEmail: " + contactEmail : "")
                + (linkedin != null ? "\nLinkedIn: " + linkedin : "")
                + (portfolio != null ? "\nPortfolio: " + portfolio : ""));
        return out;
    }

    public JsonNode draftWhatsApp(PersonalDetails pd, ProfessionalProfile profile, String company, String role, String hrName, boolean includePortfolio) {
        ObjectNode out = objectMapper.createObjectNode();
        String greeting = (hrName != null && !hrName.isBlank()) ? "Hello " + hrName + "," : "Hello,";
        String roleText = (role != null && !role.isBlank()) ? role : profile.getRoleType();
        String compText = (company != null && !company.isBlank()) ? " at " + company : "";
        List<String> topSkills = profile.getSkills().stream().map(ProfileSkill::getSkillName).limit(5).toList();
        String skillsPart = topSkills.isEmpty() ? "" : " with hands-on skills in " + String.join(", ", topSkills);
        String portfolio = includePortfolio ? firstNonBlank(profile.getPortfolioUrl()) : null;

        String msg = greeting + " I am " + pd.getFullName()
                + ", applying for the " + roleText + " role" + compText
                + " (" + profile.getExperienceCategory().name().toLowerCase(Locale.ROOT) + " profile" + skillsPart + ")."
                + (portfolio != null ? " Portfolio: " + portfolio + "." : "")
                + " Sharing my resume here for your review. Looking forward to hearing from you. Thank you!";
        out.put("message", msg);
        return out;
    }

    public JsonNode mapFormFields(
            List<Map<String, Object>> detectedFields,
            PersonalDetails pd,
            List<EducationRecord> education,
            List<ExperienceRecord> masterExperience,
            ProfessionalProfile profile,
            boolean includePortfolio) {
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode mappings = root.putArray("mappings");

        EducationRecord latestEdu = education.isEmpty() ? null : education.get(0);
        String latestEmployer = (profile.getExperiences() != null && !profile.getExperiences().isEmpty())
                ? profile.getExperiences().get(0).getOrganization()
                : (!masterExperience.isEmpty() ? masterExperience.get(0).getOrganization() : null);
        String skillsCsv = String.join(", ", profile.getSkills().stream().map(ProfileSkill::getSkillName).toList());
        String resolvedEmail = firstNonBlank(profile.getContactEmail(), pd.getEmail());
        String resolvedLinkedin = firstNonBlank(profile.getLinkedinUrl(), pd.getLinkedinUrl());
        String resolvedGithub = firstNonBlank(profile.getGithubUrl(), pd.getGithubUrl());
        String resolvedPortfolio = includePortfolio ? firstNonBlank(profile.getPortfolioUrl()) : null;
        Integer resolvedExpMonths = profile.getTotalExperienceMonths() != null
                ? profile.getTotalExperienceMonths() : pd.getTotalExperienceMonths();

        for (Map<String, Object> field : detectedFields) {
            String fieldId = String.valueOf(field.getOrDefault("fieldId", ""));
            String label = String.valueOf(field.getOrDefault("label", ""));
            String type = String.valueOf(field.getOrDefault("type", "text"));
            String lower = (label + " " + field.getOrDefault("name", "")).toLowerCase(Locale.ROOT);

            String value = null;
            String source = "UNKNOWN";
            double confidence = 0.0;
            boolean needsUserInput = false;

            if ("file".equalsIgnoreCase(type)) {
                source = "SELECTED_RESUME_COPY";
                value = "__RESUME_UPLOAD__";
                confidence = 0.95;
            } else if (lower.contains("email") || lower.contains("e-mail")) {
                value = resolvedEmail;
                source = profile.getContactEmail() != null ? "profile.contactEmail" : "personal.email";
                confidence = 0.98;
            } else if (lower.contains("phone") || lower.contains("mobile") || lower.contains("contact number") || lower.contains("whatsapp")) {
                value = pd.getMobile();
                source = "personal.mobile";
                confidence = 0.95;
            } else if (lower.contains("first name")) {
                value = pd.getFullName() != null ? pd.getFullName().split("\\s+")[0] : null;
                source = "personal.fullName";
                confidence = 0.92;
            } else if (lower.contains("last name")) {
                String[] parts = pd.getFullName() != null ? pd.getFullName().trim().split("\\s+") : new String[0];
                value = parts.length > 1 ? parts[parts.length - 1] : null;
                source = "personal.fullName";
                confidence = 0.90;
            } else if (lower.contains("name") && !lower.contains("company") && !lower.contains("college") && !lower.contains("university")) {
                value = pd.getFullName();
                source = "personal.fullName";
                confidence = 0.95;
            } else if (lower.contains("linkedin")) {
                value = resolvedLinkedin;
                source = profile.getLinkedinUrl() != null ? "profile.linkedinUrl" : "personal.linkedinUrl";
                confidence = 0.96;
            } else if (lower.contains("github")) {
                value = resolvedGithub;
                source = profile.getGithubUrl() != null ? "profile.githubUrl" : "personal.githubUrl";
                confidence = 0.96;
            } else if (lower.contains("portfolio") || lower.contains("website")) {
                value = resolvedPortfolio;
                source = includePortfolio ? "profile.portfolioUrl" : "portfolio.skipped";
                confidence = value != null ? 0.92 : 0.0;
            } else if (lower.contains("current city") || lower.contains("location") || lower.contains("city")) {
                value = pd.getCurrentCity();
                source = "personal.currentCity";
                confidence = 0.88;
            } else if (lower.contains("current ctc") || lower.contains("current salary")) {
                value = firstNonBlank(profile.getCurrentCtc(), pd.getCurrentCtc());
                source = "profile/personal.currentCtc";
                confidence = 0.90;
            } else if (lower.contains("expected ctc") || lower.contains("expected salary")) {
                value = firstNonBlank(profile.getExpectedSalary(), pd.getExpectedCtc());
                source = "profile/personal.expectedSalary";
                confidence = 0.90;
            } else if (lower.contains("notice period")) {
                value = firstNonBlank(profile.getNoticePeriod(), pd.getNoticePeriod());
                source = "profile/personal.noticePeriod";
                confidence = 0.92;
            } else if (lower.contains("experience") && (lower.contains("year") || lower.contains("total"))) {
                if (resolvedExpMonths != null && resolvedExpMonths > 0) {
                    value = String.format(Locale.ROOT, "%.1f", resolvedExpMonths / 12.0);
                } else if (profile.getExperienceCategory() == ExperienceCategory.FRESHER) {
                    value = "0";
                }
                source = profile.getTotalExperienceMonths() != null ? "profile.totalExperienceMonths" : "personal.totalExperienceMonths";
                confidence = 0.88;
            } else if (lower.contains("college") || lower.contains("university") || lower.contains("institution")) {
                value = latestEdu != null ? latestEdu.getInstitution() : null;
                source = "education.institution";
                confidence = 0.88;
            } else if (lower.contains("degree") || lower.contains("qualification")) {
                value = latestEdu != null ? latestEdu.getQualification() : null;
                source = "education.qualification";
                confidence = 0.88;
            } else if (lower.contains("cgpa") || lower.contains("percentage") || lower.contains("marks")) {
                value = latestEdu != null ? latestEdu.getMarksValue() : null;
                source = "education.marksValue";
                confidence = 0.88;
            } else if (lower.contains("graduation") || lower.contains("passing year")) {
                value = (latestEdu != null && latestEdu.getPassingYear() != null) ? String.valueOf(latestEdu.getPassingYear()) : null;
                source = "education.passingYear";
                confidence = 0.88;
            } else if (lower.contains("skill")) {
                value = skillsCsv.isBlank() ? null : skillsCsv;
                source = "profile.skills";
                confidence = 0.85;
            } else if (lower.contains("current company") || lower.contains("employer")) {
                value = latestEmployer;
                source = "profile.experiences.organization";
                confidence = 0.85;
            } else if (lower.contains("summary") || lower.contains("about") || lower.contains("cover")) {
                value = profile.getSummary();
                source = "profile.summary";
                confidence = 0.78;
            } else {
                needsUserInput = true;
            }

            if (value == null || value.isBlank()) {
                needsUserInput = true;
            }

            ObjectNode m = mappings.addObject();
            m.put("fieldId", fieldId);
            m.put("label", label);
            m.put("type", type);
            if (value != null) m.put("proposedValue", value); else m.putNull("proposedValue");
            m.put("sourceField", source);
            m.put("confidence", confidence);
            m.put("needsUserInput", needsUserInput);
            m.put("validated", !needsUserInput);
            m.put("validationNote", needsUserInput ? "No verified user data found — please review and enter manually." : "Matched from selected profile / master data.");
        }
        return root;
    }

    public JsonNode classifyEmployerReply(String companyName, String jobTitle, String subject, String body) {
        String combined = ((subject == null ? "" : subject) + "\n" + (body == null ? "" : body)).toLowerCase(Locale.ROOT);
        String classification = "OTHER";
        String suggestedStatus = null;
        String actionItems = "";

        if (combined.contains("offer letter") || combined.contains("pleased to offer")
                || combined.contains("congratulations") && (combined.contains("selected") || combined.contains("offer"))) {
            classification = "OFFER";
            suggestedStatus = "INTERVIEW";
            actionItems = "Review offer details and respond promptly.";
        } else if (combined.contains("interview") || combined.contains("technical round")
                || combined.contains("screening call") || combined.contains("shortlisted")
                || combined.contains("assessment") || combined.contains("coding test")
                || combined.contains("hackerrank") || combined.contains("meet.google.com")
                || combined.contains("zoom.us") || combined.contains("teams.microsoft.com")
                || combined.contains("schedule a call") || combined.contains("available for a call")) {
            classification = "INTERVIEW";
            suggestedStatus = "INTERVIEW";
            actionItems = "Check proposed date/time or assessment link and confirm your slot.";
        } else if (combined.contains("unfortunately") || combined.contains("regret to inform")
                || combined.contains("not moving forward") || combined.contains("not selected")
                || combined.contains("other candidates") || combined.contains("position has been filled")
                || combined.contains("decided not to proceed")) {
            classification = "REJECTED";
            suggestedStatus = "REJECTED";
        } else if (combined.contains("current ctc") || combined.contains("expected ctc")
                || combined.contains("notice period") || combined.contains("availability")
                || combined.contains("please share") || combined.contains("could you share")
                || combined.contains("kindly share") || combined.contains("updated resume")
                || combined.contains("current location") || combined.contains("?")) {
            classification = "INFO_REQUESTED";
            actionItems = "HR asked for additional details. Review the email and send a quick reply.";
        } else if (combined.contains("thank you for applying") || combined.contains("received your application")
                || combined.contains("auto-reply") || combined.contains("out of office")
                || combined.contains("application has been received")) {
            classification = "ACKNOWLEDGED";
        }

        String snippet = body == null ? "" : body.replaceAll("\\s+", " ").trim();
        if (snippet.length() > 220) snippet = snippet.substring(0, 220) + "...";

        ObjectNode out = objectMapper.createObjectNode();
        out.put("classification", classification);
        if (suggestedStatus != null) out.put("suggestedStatus", suggestedStatus); else out.putNull("suggestedStatus");
        out.put("summary", (companyName != null ? companyName : "Employer") + " replied (" + classification.replace('_', ' ') + "): " + (snippet.isBlank() ? (subject != null ? subject : "No preview text") : snippet));
        out.put("actionItems", actionItems);
        return out;
    }

    public JsonNode classifyExternalCompanyEmail(String fromEmail, String fromName, String subject, String body) {
        String lowerSubj = (subject == null ? "" : subject).toLowerCase(Locale.ROOT);
        String combined = (lowerSubj + "\n" + (body == null ? "" : body)).toLowerCase(Locale.ROOT);

        boolean looksSpamOrPersonal = lowerSubj.contains("otp") || lowerSubj.contains("verification code")
                || lowerSubj.contains("password reset") || lowerSubj.contains("invoice")
                || lowerSubj.contains("order confirmed") || lowerSubj.contains("delivery")
                || lowerSubj.contains("bank statement") || lowerSubj.contains("debited")
                || lowerSubj.contains("credited") || lowerSubj.contains("newsletter")
                || lowerSubj.contains("unsubscribe");

        boolean looksCareer = !looksSpamOrPersonal && (
                combined.contains("interview") || combined.contains("shortlisted")
                        || combined.contains("assessment") || combined.contains("coding test")
                        || combined.contains("online test") || combined.contains("offer letter")
                        || combined.contains("job application") || combined.contains("thank you for applying")
                        || combined.contains("hiring") || combined.contains("recruiter")
                        || combined.contains("talent acquisition") || combined.contains("screening call")
                        || combined.contains("technical round") || combined.contains("hr round")
                        || combined.contains("next steps") || combined.contains("candidature")
                        || combined.contains("regret to inform") || combined.contains("not moving forward")
        );

        String classification = "OTHER";
        String actionItems = "";
        if (combined.contains("offer letter") || (combined.contains("congratulations") && combined.contains("offer"))) {
            classification = "OFFER";
            actionItems = "Review offer letter and respond promptly.";
        } else if (combined.contains("assessment") || combined.contains("coding test") || combined.contains("online test")
                || combined.contains("hackerrank") || combined.contains("codility") || combined.contains("mettl")) {
            classification = "ASSESSMENT";
            actionItems = "Check test deadline and link in your inbox.";
        } else if (combined.contains("interview") || combined.contains("shortlisted")
                || combined.contains("technical round") || combined.contains("screening call")
                || combined.contains("meet.google.com") || combined.contains("zoom.us")) {
            classification = "INTERVIEW";
            actionItems = "Check proposed interview date/time or link and reply to confirm.";
        } else if (combined.contains("unfortunately") || combined.contains("regret to inform") || combined.contains("not moving forward")) {
            classification = "REJECTED";
        } else if (combined.contains("notice period") || combined.contains("expected ctc") || combined.contains("please share")) {
            classification = "INFO_REQUESTED";
            actionItems = "HR requested details — reply with your updated info.";
        } else if (combined.contains("thank you for applying") || combined.contains("received your application")) {
            classification = "ACKNOWLEDGED";
        } else if (looksCareer) {
            classification = "RECRUITER_OUTREACH";
        }

        String company = (fromName != null && !fromName.isBlank()) ? fromName.trim() : deriveCompanyFromEmail(fromEmail);
        String snippet = body == null ? "" : body.replaceAll("\\s+", " ").trim();
        if (snippet.length() > 220) snippet = snippet.substring(0, 220) + "...";

        ObjectNode out = objectMapper.createObjectNode();
        out.put("isCareerRelated", looksCareer);
        out.put("companyName", company);
        out.put("roleTitle", "");
        out.put("classification", classification);
        out.put("summary", company + " sent a " + classification.replace('_', ' ').toLowerCase(Locale.ROOT)
                + " email: " + (subject != null && !subject.isBlank() ? subject : snippet));
        out.put("actionItems", actionItems);
        return out;
    }

    private String deriveCompanyFromEmail(String email) {
        if (email == null || !email.contains("@")) return "External Company";
        String domain = email.substring(email.indexOf('@') + 1).toLowerCase(Locale.ROOT);
        String[] parts = domain.split("\\.");
        if (parts.length >= 2) {
            String base = parts[0];
            if (base.equals("mail") || base.equals("careers") || base.equals("jobs") || base.equals("hr")) {
                base = parts.length >= 3 ? parts[1] : base;
            }
            return base.substring(0, 1).toUpperCase(Locale.ROOT) + base.substring(1);
        }
        return domain;
    }

    public JsonNode draftFollowUpReply(
            PersonalDetails pd,
            ProfessionalProfile profile,
            String companyName,
            String jobTitle,
            String hrName,
            String originalSubject,
            String employerMessage,
            String userInstruction) {
        String greeting = (hrName != null && !hrName.isBlank()) ? "Dear " + hrName + "," : "Dear Hiring Team,";
        String subj = (originalSubject != null && !originalSubject.isBlank())
                ? (originalSubject.toLowerCase(Locale.ROOT).startsWith("re:") ? originalSubject : "Re: " + originalSubject)
                : "Re: Application for " + (jobTitle != null ? jobTitle : "Role");

        String contactEmail = firstNonBlank(profile != null ? profile.getContactEmail() : null, pd.getEmail());
        String notice = firstNonBlank(profile != null ? profile.getNoticePeriod() : null, pd.getNoticePeriod());
        String expectedCtc = firstNonBlank(profile != null ? profile.getExpectedSalary() : null, pd.getExpectedCtc());
        String currentCtc = firstNonBlank(profile != null ? profile.getCurrentCtc() : null, pd.getCurrentCtc());
        String lowerMsg = employerMessage == null ? "" : employerMessage.toLowerCase(Locale.ROOT);

        StringBuilder body = new StringBuilder();
        body.append(greeting).append("\n\n");
        body.append("Thank you for getting back to me regarding the ")
                .append(jobTitle != null ? jobTitle : "opportunity")
                .append(companyName != null && !companyName.isBlank() ? " at " + companyName : "")
                .append(".\n\n");
        if (userInstruction != null && !userInstruction.isBlank()) {
            body.append(userInstruction.trim()).append("\n\n");
        }
        StringBuilder details = new StringBuilder();
        if (lowerMsg.contains("notice") && notice != null) details.append("- Notice Period: ").append(notice).append("\n");
        if (lowerMsg.contains("current ctc") && currentCtc != null) details.append("- Current CTC: ").append(currentCtc).append("\n");
        if ((lowerMsg.contains("expected") || lowerMsg.contains("ctc") || lowerMsg.contains("salary")) && expectedCtc != null) {
            details.append("- Expected CTC: ").append(expectedCtc).append("\n");
        }
        if (lowerMsg.contains("location") && pd.getCurrentCity() != null) {
            details.append("- Current Location: ").append(pd.getCurrentCity()).append("\n");
        }
        if (!details.isEmpty()) {
            body.append("As requested, please find my details below:\n").append(details).append("\n");
        } else if (userInstruction == null || userInstruction.isBlank()) {
            body.append("I am very interested in moving forward and would be happy to connect at a time convenient for you.\n\n");
        }
        body.append("Please let me know if you need any additional information.\n\n");
        body.append("Best regards,\n").append(pd.getFullName());
        if (pd.getMobile() != null && !pd.getMobile().isBlank()) body.append("\nPhone: ").append(pd.getMobile());
        if (contactEmail != null) body.append("\nEmail: ").append(contactEmail);

        ObjectNode out = objectMapper.createObjectNode();
        out.put("subject", subj);
        out.put("body", body.toString());
        return out;
    }

    public JsonNode tailorResumeForJob(
            PersonalDetails pd,
            ProfessionalProfile profile,
            List<EducationRecord> education,
            List<UserProject> selectedProjects,
            List<String> curatedSkills,
            String originalResumeText,
            String companyName,
            String jobTitle,
            String requiredSkillsCsv,
            String jobDescription,
            boolean includePortfolio) {
        String jdCombined = ((jobTitle == null ? "" : jobTitle) + " "
                + (requiredSkillsCsv == null ? "" : requiredSkillsCsv) + " "
                + (jobDescription == null ? "" : jobDescription)).toLowerCase(Locale.ROOT);
        String origLower = (originalResumeText == null ? "" : originalResumeText).toLowerCase(Locale.ROOT);

        boolean hasCuratedSkills = curatedSkills != null && !curatedSkills.isEmpty();
        List<String> baseSkills = hasCuratedSkills
                ? curatedSkills.stream().filter(s -> s != null && !s.isBlank()).map(String::trim).distinct().toList()
                : (profile != null
                ? profile.getSkills().stream().map(ProfileSkill::getSkillName).toList()
                : List.of());

        List<String> jdSkills = new ArrayList<>();
        if (requiredSkillsCsv != null && !requiredSkillsCsv.isBlank()) {
            for (String s : requiredSkillsCsv.split(",")) {
                if (!s.isBlank()) jdSkills.add(s.trim());
            }
        }
        for (String ks : KNOWN_SKILLS) {
            if (jdCombined.contains(ks.toLowerCase(Locale.ROOT))
                    && jdSkills.stream().noneMatch(x -> x.equalsIgnoreCase(ks))) {
                jdSkills.add(ks);
            }
        }

        List<String> matchedKeywords = new ArrayList<>();
        List<String> missingKeywords = new ArrayList<>();
        for (String skill : jdSkills) {
            String sl = skill.toLowerCase(Locale.ROOT);
            boolean hasSkill = baseSkills.stream().anyMatch(ps -> ps.equalsIgnoreCase(skill))
                    || (!hasCuratedSkills && origLower.contains(sl));
            if (hasSkill) matchedKeywords.add(skill);
            else missingKeywords.add(skill);
        }

        // Prioritize JD-matched skills first while respecting user's curated skill list
        LinkedHashSet<String> orderedSkills = new LinkedHashSet<>();
        for (String s : baseSkills) {
            if (matchedKeywords.stream().anyMatch(mk -> mk.equalsIgnoreCase(s))) {
                orderedSkills.add(s);
            }
        }
        orderedSkills.addAll(baseSkills);

        String contactEmail = firstNonBlank(profile != null ? profile.getContactEmail() : null, pd.getEmail());
        String linkedin = firstNonBlank(profile != null ? profile.getLinkedinUrl() : null, pd.getLinkedinUrl());
        String github = firstNonBlank(profile != null ? profile.getGithubUrl() : null, pd.getGithubUrl());
        String portfolio = includePortfolio ? firstNonBlank(profile != null ? profile.getPortfolioUrl() : null) : null;
        String targetRole = (jobTitle != null && !jobTitle.isBlank()) ? jobTitle : (profile != null ? profile.getRoleType() : "Software Developer");

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><style>")
                .append("@page{size:A4;margin:10mm;}*{box-sizing:border-box;}")
                .append("body{font-family:'Segoe UI',Arial,sans-serif;color:#111827;font-size:10.5pt;line-height:1.42;margin:0;padding:0;}")
                .append(".header{border-bottom:2px solid #0e7490;padding-bottom:8px;margin-bottom:10px;}")
                .append(".name{font-size:20pt;font-weight:700;color:#0f172a;margin:0;}")
                .append(".role{font-size:11pt;font-weight:600;color:#0e7490;margin:2px 0 6px;}")
                .append(".contact{font-size:9pt;color:#475569;display:flex;flex-wrap:wrap;gap:10px;}")
                .append("h2{font-size:10.5pt;text-transform:uppercase;letter-spacing:0.6px;color:#0e7490;border-bottom:1px solid #cbd5e1;padding-bottom:2px;margin:12px 0 6px;}")
                .append("p{margin:0 0 6px;}ul{margin:4px 0 8px 18px;padding:0;}li{margin-bottom:3px;}")
                .append(".item-head{display:flex;justify-content:space-between;font-weight:600;color:#0f172a;}")
                .append(".sub{font-size:9.5pt;color:#475569;margin-bottom:3px;}")
                .append("</style></head><body>");

        html.append("<div class=\"header\">")
                .append("<h1 class=\"name\">").append(escHtml(pd.getFullName())).append("</h1>")
                .append("<div class=\"role\">").append(escHtml(targetRole)).append("</div>")
                .append("<div class=\"contact\">");
        if (contactEmail != null) html.append("<span>").append(escHtml(contactEmail)).append("</span>");
        if (pd.getMobile() != null && !pd.getMobile().isBlank()) html.append("<span>").append(escHtml(pd.getMobile())).append("</span>");
        if (pd.getCurrentCity() != null && !pd.getCurrentCity().isBlank()) html.append("<span>").append(escHtml(pd.getCurrentCity())).append("</span>");
        if (linkedin != null) html.append("<span>").append(escHtml(linkedin)).append("</span>");
        if (github != null) html.append("<span>").append(escHtml(github)).append("</span>");
        if (portfolio != null) html.append("<span>").append(escHtml(portfolio)).append("</span>");
        html.append("</div></div>");

        if (profile != null && profile.getSummary() != null && !profile.getSummary().isBlank()) {
            html.append("<h2>Professional Summary</h2><p>")
                    .append(escHtml(profile.getSummary()))
                    .append(matchedKeywords.isEmpty() ? "" : " Strong alignment with " + escHtml(String.join(", ", matchedKeywords.stream().limit(6).toList())) + ".")
                    .append("</p>");
        }

        if (!orderedSkills.isEmpty()) {
            html.append("<h2>Technical Skills</h2><p>")
                    .append(escHtml(String.join(" • ", orderedSkills)))
                    .append("</p>");
        }

        if (profile != null && profile.getExperiences() != null && !profile.getExperiences().isEmpty()) {
            html.append("<h2>Experience</h2>");
            for (ProfileExperience exp : profile.getExperiences()) {
                String dates = (exp.getStartDate() != null ? exp.getStartDate().toString() : "")
                        + " – " + (exp.isCurrentlyWorking() ? "Present" : (exp.getEndDate() != null ? exp.getEndDate().toString() : ""));
                html.append("<div class=\"item-head\"><span>")
                        .append(escHtml(exp.getDesignationOrRole())).append(" — ").append(escHtml(exp.getOrganization()))
                        .append("</span><span>").append(escHtml(dates.trim())).append("</span></div>");
                if (exp.getTechnologies() != null && !exp.getTechnologies().isBlank()) {
                    html.append("<div class=\"sub\">Tech: ").append(escHtml(exp.getTechnologies())).append("</div>");
                }
                if (exp.getResponsibilities() != null && !exp.getResponsibilities().isBlank()) {
                    html.append("<ul>");
                    for (String line : exp.getResponsibilities().split("\\r?\\n|(?<=\\.)\\s+")) {
                        if (!line.isBlank()) html.append("<li>").append(escHtml(line.replaceFirst("^[•\\-*]\\s*", "").trim())).append("</li>");
                    }
                    html.append("</ul>");
                }
            }
        }

        if (selectedProjects != null && !selectedProjects.isEmpty()) {
            html.append("<h2>Key Projects</h2>");
            for (UserProject proj : selectedProjects) {
                String meta = proj.getTechnologies() != null ? proj.getTechnologies() : "";
                if (proj.getDuration() != null && !proj.getDuration().isBlank()) {
                    meta = meta.isBlank() ? proj.getDuration() : meta + " | " + proj.getDuration();
                }
                html.append("<div class=\"item-head\"><span>").append(escHtml(proj.getTitle()))
                        .append(proj.getRole() != null && !proj.getRole().isBlank() ? " (" + escHtml(proj.getRole()) + ")" : "")
                        .append("</span><span>").append(escHtml(meta)).append("</span></div>");
                List<String> bullets = condenseProjectBullets(proj.getDetailedDescription(), proj.getHighlights(), jdSkills);
                if (!bullets.isEmpty()) {
                    html.append("<ul>");
                    for (String b : bullets) {
                        html.append("<li>").append(escHtml(b)).append("</li>");
                    }
                    html.append("</ul>");
                }
            }
        } else if (profile != null && profile.getProjects() != null && !profile.getProjects().isEmpty()) {
            html.append("<h2>Key Projects</h2>");
            for (ProfileProject proj : profile.getProjects()) {
                html.append("<div class=\"item-head\"><span>").append(escHtml(proj.getTitle())).append("</span>")
                        .append("<span>").append(escHtml(proj.getTechnologies() != null ? proj.getTechnologies() : "")).append("</span></div>");
                if (proj.getDescription() != null && !proj.getDescription().isBlank()) {
                    html.append("<p>").append(escHtml(proj.getDescription())).append("</p>");
                }
            }
        }

        if (education != null && !education.isEmpty()) {
            html.append("<h2>Education</h2>");
            for (EducationRecord edu : education) {
                html.append("<div class=\"item-head\"><span>")
                        .append(escHtml(edu.getQualification()))
                        .append(edu.getFieldOfStudy() != null && !edu.getFieldOfStudy().isBlank() ? " (" + escHtml(edu.getFieldOfStudy()) + ")" : "")
                        .append(" — ").append(escHtml(edu.getInstitution()))
                        .append("</span><span>").append(edu.getPassingYear() != null ? edu.getPassingYear() : "").append("</span></div>");
                if (edu.getMarksValue() != null && !edu.getMarksValue().isBlank()) {
                    html.append("<div class=\"sub\">").append(escHtml(edu.getGradeType() != null ? edu.getGradeType() : "Score"))
                            .append(": ").append(escHtml(edu.getMarksValue())).append("</div>");
                }
            }
        }

        html.append("</body></html>");

        int totalJd = Math.max(1, jdSkills.size());
        int scoreBefore = Math.min(88, Math.max(45, (int) Math.round(50.0 + 35.0 * matchedKeywords.size() / totalJd)));
        int scoreAfter = Math.min(96, scoreBefore + (matchedKeywords.isEmpty() ? 4 : 12));

        String safeName = (pd.getFullName() != null ? pd.getFullName() : "Resume").replaceAll("[^a-zA-Z0-9]+", "_");
        String safeComp = (companyName != null && !companyName.isBlank() && !"Company".equalsIgnoreCase(companyName))
                ? "_" + companyName.replaceAll("[^a-zA-Z0-9]+", "_") : "";
        String safeRole = "_" + targetRole.replaceAll("[^a-zA-Z0-9]+", "_");

        ObjectNode out = objectMapper.createObjectNode();
        out.put("suggestedFilename", (safeName + safeComp + safeRole + ".pdf").replaceAll("_+", "_"));
        out.put("atsMatchScoreBefore", scoreBefore);
        out.put("atsMatchScoreAfter", scoreAfter);
        ArrayNode added = out.putArray("addedKeywords");
        matchedKeywords.forEach(added::add);
        ArrayNode missing = out.putArray("missingJdSkills");
        missingKeywords.forEach(missing::add);
        ArrayNode notes = out.putArray("tailoringSummary");
        notes.add("Prioritized " + matchedKeywords.size() + " JD-aligned skills at the top of Technical Skills.");
        notes.add("Tailored headline and professional summary for " + targetRole + ".");
        notes.add("Preserved truthful verified profile & education data without fabricating employers or degrees.");
        out.put("resumeHtml", html.toString());
        return out;
    }

    private List<String> condenseProjectBullets(String description, String highlights, List<String> jdSkills) {
        List<String> candidates = new ArrayList<>();
        String combined = ((highlights != null ? highlights : "") + "\n" + (description != null ? description : "")).trim();
        if (combined.isBlank()) return candidates;
        for (String line : combined.split("\\r?\\n|(?<=\\.)\\s+")) {
            String clean = line.replaceFirst("^[•\\-*\\d.)]+\\s*", "").trim();
            if (clean.length() >= 15) {
                if (clean.length() > 190) clean = clean.substring(0, 187).trim() + "...";
                candidates.add(clean);
            }
        }
        // Rank JD-relevant sentences first and keep top 3 concise bullets
        candidates.sort((a, b) -> {
            int sa = scoreLineForJd(a, jdSkills);
            int sb = scoreLineForJd(b, jdSkills);
            return Integer.compare(sb, sa);
        });
        return candidates.stream().distinct().limit(3).toList();
    }

    private int scoreLineForJd(String line, List<String> jdSkills) {
        if (jdSkills == null || jdSkills.isEmpty()) return 0;
        String lower = line.toLowerCase(Locale.ROOT);
        int score = 0;
        for (String k : jdSkills) {
            if (lower.contains(k.toLowerCase(Locale.ROOT))) score++;
        }
        return score;
    }

    private String escHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) return v.trim();
        }
        return null;
    }

    private String firstMatch(Pattern p, String text) {
        Matcher m = p.matcher(text);
        return m.find() ? m.group().trim() : null;
    }

    private String extractValidPhone(String text) {
        Matcher m = PHONE_PATTERN.matcher(text);
        while (m.find()) {
            String candidate = m.group().trim();
            String digits = candidate.replaceAll("\\D", "");
            if (digits.length() >= 10 && digits.length() <= 13) {
                return candidate;
            }
        }
        return null;
    }

    private String extractLabeledLine(String text, List<String> prefixes) {
        for (String line : text.split("\\r?\\n")) {
            String trimmed = line.trim();
            String lower = trimmed.toLowerCase(Locale.ROOT);
            for (String prefix : prefixes) {
                if (lower.startsWith(prefix + ":") || lower.startsWith(prefix + " -")) {
                    String val = trimmed.substring(prefix.length() + 1).replaceFirst("^[:\\-\\s]+", "").trim();
                    if (!val.isBlank()) return val;
                }
            }
        }
        return null;
    }

    private String detectWorkMode(String lower) {
        if (lower.contains("remote")) return "REMOTE";
        if (lower.contains("hybrid")) return "HYBRID";
        if (lower.contains("onsite") || lower.contains("on-site") || lower.contains("work from office")) return "ONSITE";
        return null;
    }

    private void putNullable(ObjectNode node, String field, String val) {
        if (val == null || val.isBlank()) node.putNull(field);
        else node.put(field, val);
    }
}
