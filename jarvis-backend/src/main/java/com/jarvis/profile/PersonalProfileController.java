package com.jarvis.profile;

import com.jarvis.auth.JarvisUserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/me")
public class PersonalProfileController {

    private final PersonalProfileService service;

    public PersonalProfileController(PersonalProfileService service) {
        this.service = service;
    }

    @GetMapping("/personal")
    public PersonalDetails getPersonal(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return service.getOrCreatePersonalDetails(principal.getUserId(), principal.getEmail(), principal.getFullName());
    }

    @PutMapping("/personal")
    public PersonalDetails updatePersonal(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @Valid @RequestBody PersonalProfileService.PersonalDetailsRequest request) {
        return service.updatePersonalDetails(principal.getUserId(), request);
    }

    @GetMapping("/photos")
    public List<UserPhoto> listPhotos(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return service.listPhotos(principal.getUserId());
    }

    @PostMapping(value = "/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public UserPhoto uploadPhoto(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "600") int maxDimension,
            @RequestParam(defaultValue = "0.82") float quality) {
        return service.uploadPhoto(principal.getUserId(), principal.getEmail(), file, maxDimension, quality);
    }

    @GetMapping("/photos/{photoId}/file")
    public ResponseEntity<byte[]> downloadPhoto(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String photoId,
            @RequestParam(defaultValue = "true") boolean optimized) {
        UserPhoto photo = service.getPhoto(principal.getUserId(), photoId);
        byte[] bytes = service.loadPhotoBytes(principal.getUserId(), photoId, optimized);
        String contentType = (optimized && photo.getOptimizedContentType() != null)
                ? photo.getOptimizedContentType()
                : photo.getOriginalContentType();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(contentType))
                .body(bytes);
    }

    @GetMapping("/education")
    public List<EducationRecord> listEducation(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return service.listEducation(principal.getUserId());
    }

    @PostMapping("/education")
    public EducationRecord createEducation(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @Valid @RequestBody PersonalProfileService.EducationRequest request) {
        return service.createEducation(principal.getUserId(), request);
    }

    @PutMapping("/education/{id}")
    public EducationRecord updateEducation(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @Valid @RequestBody PersonalProfileService.EducationRequest request) {
        return service.updateEducation(principal.getUserId(), id, request);
    }

    @DeleteMapping("/education/{id}")
    public Map<String, String> deleteEducation(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        service.deleteEducation(principal.getUserId(), id);
        return Map.of("status", "deleted");
    }

    @GetMapping("/experience")
    public List<ExperienceRecord> listExperience(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return service.listExperience(principal.getUserId());
    }

    @PostMapping("/experience")
    public ExperienceRecord createExperience(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @Valid @RequestBody PersonalProfileService.ExperienceRequest request) {
        return service.createExperience(principal.getUserId(), request);
    }

    @PutMapping("/experience/{id}")
    public ExperienceRecord updateExperience(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @Valid @RequestBody PersonalProfileService.ExperienceRequest request) {
        return service.updateExperience(principal.getUserId(), id, request);
    }

    @DeleteMapping("/experience/{id}")
    public Map<String, String> deleteExperience(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        service.deleteExperience(principal.getUserId(), id);
        return Map.of("status", "deleted");
    }
}
