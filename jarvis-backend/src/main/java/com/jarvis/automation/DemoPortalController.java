package com.jarvis.automation;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Local safe test portals for demonstrating & verifying Jarvis Playwright form inspection,
 * field mapping, file upload, CAPTCHA pause detection, and explicit-approval submission.
 */
@RestController
@RequestMapping("/demo-portal")
public class DemoPortalController {

    @GetMapping(value = "/career-form", produces = MediaType.TEXT_HTML_VALUE)
    public String careerForm() {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8" />
                  <title>Acme Tech Careers — Software Engineer Application</title>
                  <style>
                    body { font-family: system-ui, sans-serif; background: #0f172a; color: #e2e8f0; max-width: 680px; margin: 40px auto; padding: 24px; }
                    .card { background: #1e293b; border: 1px solid #334155; border-radius: 12px; padding: 24px; }
                    label { display: block; margin-top: 14px; font-weight: 600; font-size: 14px; }
                    input, textarea, select { width: 100%; box-sizing: border-box; margin-top: 6px; padding: 10px; border-radius: 8px; border: 1px solid #475569; background: #0f172a; color: #f8fafc; }
                    button { margin-top: 20px; background: #2563eb; color: #fff; border: none; padding: 12px 24px; border-radius: 8px; font-weight: 600; cursor: pointer; }
                    #confirmation { display: none; margin-top: 20px; padding: 16px; background: #064e3b; border: 1px solid #10b981; border-radius: 8px; }
                  </style>
                </head>
                <body>
                  <div class="card">
                    <h1>Acme Tech Careers</h1>
                    <p>Applying for: <strong>Java Full Stack Engineer</strong> (Bengaluru / Hybrid)</p>
                    <form id="careerForm">
                      <label for="full_name">Full Name *</label>
                      <input id="full_name" name="fullName" type="text" required />

                      <label for="email">Email Address *</label>
                      <input id="email" name="email" type="email" required />

                      <label for="phone">Mobile Number *</label>
                      <input id="phone" name="phone" type="tel" required />

                      <label for="city">Current City</label>
                      <input id="city" name="currentCity" type="text" />

                      <label for="linkedin">LinkedIn Profile URL</label>
                      <input id="linkedin" name="linkedinUrl" type="url" />

                      <label for="skills">Key Technical Skills</label>
                      <input id="skills" name="skills" type="text" />

                      <label for="experience_years">Total Years of Experience</label>
                      <input id="experience_years" name="experienceYears" type="text" />

                      <label for="resume_file">Upload Resume (PDF) *</label>
                      <input id="resume_file" name="resume" type="file" accept=".pdf,.doc,.docx" required />

                      <label for="summary">Why are you interested in this role?</label>
                      <textarea id="summary" name="coverSummary" rows="3"></textarea>

                      <button type="submit" id="submitBtn">Submit Application</button>
                    </form>
                    <div id="confirmation"></div>
                  </div>
                  <script>
                    document.getElementById('careerForm').addEventListener('submit', function(e) {
                      e.preventDefault();
                      const ref = 'ACME-APP-' + Math.floor(100000 + Math.random() * 900000);
                      const fileInput = document.getElementById('resume_file');
                      const fname = fileInput.files && fileInput.files[0] ? fileInput.files[0].name : 'none';
                      const box = document.getElementById('confirmation');
                      box.style.display = 'block';
                      box.innerHTML = '<h3>Application Submitted Successfully!</h3><p>Confirmation Reference: <strong>' + ref + '</strong></p><p>Attached Resume: ' + fname + '</p>';
                      document.getElementById('careerForm').style.display = 'none';
                    });
                  </script>
                </body>
                </html>
                """;
    }

    @GetMapping(value = "/captcha-demo", produces = MediaType.TEXT_HTML_VALUE)
    public String captchaDemo() {
        return """
                <!DOCTYPE html>
                <html lang="en">
                <head><meta charset="UTF-8" /><title>Protected Portal — Verification Required</title></head>
                <body style="font-family:system-ui;padding:40px;background:#0f172a;color:#e2e8f0;">
                  <h1>Security Verification Required</h1>
                  <div class="g-recaptcha" data-sitekey="demo-site-key">Please verify you are human (CAPTCHA) before continuing.</div>
                </body>
                </html>
                """;
    }
}
