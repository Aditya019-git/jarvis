package com.jarvis.document;

import com.jarvis.auth.JarvisUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/resume-builder")
public class ResumeBuilderController {

    private final ResumeBuilderService resumeBuilderService;

    public ResumeBuilderController(ResumeBuilderService resumeBuilderService) {
        this.resumeBuilderService = resumeBuilderService;
    }

    @PostMapping("/generate")
    public Map<String, Object> generate(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @Valid @RequestBody ResumeBuilderService.GenerateTailoredResumeRequest req) {
        return resumeBuilderService.generateTailoredResume(
                principal.getUserId(), principal.getEmail(), principal.getRole(), req);
    }

    @PostMapping("/save-pdf")
    public Map<String, Object> savePdf(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @Valid @RequestBody ResumeBuilderService.SaveTailoredResumeRequest req) {
        return resumeBuilderService.saveTailoredResumePdf(
                principal.getUserId(), principal.getEmail(), req);
    }
}
