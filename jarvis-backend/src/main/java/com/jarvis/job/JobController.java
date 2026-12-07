package com.jarvis.job;

import com.jarvis.auth.JarvisUserPrincipal;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/jobs")
public class JobController {

    private final JobService jobService;

    public JobController(JobService jobService) {
        this.jobService = jobService;
    }

    @GetMapping
    public List<Job> list(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return jobService.listJobs(principal.getUserId());
    }

    @GetMapping("/{id}")
    public Job get(@AuthenticationPrincipal JarvisUserPrincipal principal, @PathVariable String id) {
        return jobService.getJob(principal.getUserId(), id);
    }

    @PostMapping("/intake/text")
    public Job intakeText(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @RequestBody JobService.TextIntakeRequest req) {
        return jobService.intakeFromText(principal.getUserId(), principal.getRole(), req);
    }

    @PostMapping(value = "/intake/screenshot", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Job intakeScreenshot(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "sourceUrl", required = false) String sourceUrl) {
        return jobService.intakeFromScreenshot(principal.getUserId(), principal.getRole(), file, sourceUrl);
    }

    @PostMapping("/intake/url")
    public Job intakeUrl(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @RequestBody JobService.UrlIntakeRequest req) {
        return jobService.intakeFromUrl(principal.getUserId(), principal.getRole(), req);
    }

    @PostMapping("/intake/json")
    public Job intakeJson(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @RequestBody JobService.JobUpdateRequest req) {
        return jobService.intakeFromJson(principal.getUserId(), req);
    }

    @PutMapping("/{id}")
    public Job update(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @RequestBody JobService.JobUpdateRequest req) {
        return jobService.updateJob(principal.getUserId(), id, req);
    }

    @DeleteMapping("/{id}")
    public Map<String, String> delete(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        jobService.deleteJob(principal.getUserId(), id);
        return Map.of("status", "deleted");
    }

    @GetMapping("/{id}/screenshot")
    public ResponseEntity<byte[]> screenshot(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        byte[] bytes = jobService.loadScreenshotBytes(principal.getUserId(), id);
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(bytes);
    }

    @PostMapping("/{id}/recommend-profiles")
    public Map<String, Object> recommendProfiles(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        return jobService.recommendProfiles(principal.getUserId(), principal.getRole(), id);
    }
}
