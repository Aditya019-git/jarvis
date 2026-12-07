package com.jarvis.profile;

import com.jarvis.common.ApiException;
import com.jarvis.common.AuditService;
import com.jarvis.common.EncryptionService;
import com.jarvis.common.RateLimiterService;
import com.jarvis.document.DocumentProcessingService;
import com.jarvis.document.FileStorageService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Service
public class PersonalProfileService {

    private final PersonalDetailsRepository personalDetailsRepository;
    private final UserPhotoRepository userPhotoRepository;
    private final EducationRecordRepository educationRepository;
    private final ExperienceRecordRepository experienceRepository;
    private final FileStorageService storageService;
    private final DocumentProcessingService processingService;
    private final EncryptionService encryptionService;
    private final RateLimiterService rateLimiter;
    private final AuditService auditService;

    public PersonalProfileService(
            PersonalDetailsRepository personalDetailsRepository,
            UserPhotoRepository userPhotoRepository,
            EducationRecordRepository educationRepository,
            ExperienceRecordRepository experienceRepository,
            FileStorageService storageService,
            DocumentProcessingService processingService,
            EncryptionService encryptionService,
            RateLimiterService rateLimiter,
            AuditService auditService) {
        this.personalDetailsRepository = personalDetailsRepository;
        this.userPhotoRepository = userPhotoRepository;
        this.educationRepository = educationRepository;
        this.experienceRepository = experienceRepository;
        this.storageService = storageService;
        this.processingService = processingService;
        this.encryptionService = encryptionService;
        this.rateLimiter = rateLimiter;
        this.auditService = auditService;
    }

    public PersonalDetails getOrCreatePersonalDetails(String userId, String email, String fullName) {
        return personalDetailsRepository.findByUserId(userId).orElseGet(() -> {
            PersonalDetails pd = new PersonalDetails();
            pd.setUserId(userId);
            pd.setEmail(email);
            pd.setFullName(fullName);
            pd.setUpdatedAt(Instant.now());
            return personalDetailsRepository.save(pd);
        });
    }

    @Transactional
    public PersonalDetails updatePersonalDetails(String userId, PersonalDetailsRequest req) {
        PersonalDetails pd = personalDetailsRepository.findByUserId(userId)
                .orElseThrow(() -> ApiException.notFound("Personal details not found"));
        pd.setFullName(req.fullName());
        pd.setEmail(req.email());
        pd.setMobile(req.mobile());
        pd.setAlternatePhone(req.alternatePhone());
        pd.setDateOfBirth(req.dateOfBirth());
        pd.setGender(req.gender());
        pd.setCurrentCity(req.currentCity());
        pd.setPreferredLocations(req.preferredLocations());
        pd.setAddress(req.address());
        pd.setLinkedinUrl(req.linkedinUrl());
        pd.setGithubUrl(req.githubUrl());
        pd.setPortfolioUrl(req.portfolioUrl());
        pd.setCurrentCtc(req.currentCtc());
        pd.setExpectedCtc(req.expectedCtc());
        pd.setNoticePeriod(req.noticePeriod());
        pd.setTotalExperienceMonths(req.totalExperienceMonths() != null ? req.totalExperienceMonths() : 0);
        pd.setNationality(req.nationality());
        pd.setCustomFieldsJson(req.customFieldsJson());
        pd.setUpdatedAt(Instant.now());
        return personalDetailsRepository.save(pd);
    }

    /**
     * FR-006, FR-007, AC-003: Preserves original photo immutably and generates optimized derivative.
     */
    @Transactional
    public UserPhoto uploadPhoto(String userId, String userEmail, MultipartFile file, int maxDimension, float quality) {
        rateLimiter.checkLimit("photo-upload:" + userId, 15, 60);
        DocumentProcessingService.ValidatedFile validated = processingService.validateUpload(file, true);

        String originalKey = storageService.store("photos/original", validated.extension(), validated.bytes());
        String checksum = encryptionService.sha256Hex(validated.bytes());

        DocumentProcessingService.ImageOptimizationResult optimized =
                processingService.optimizeProfilePhoto(validated.bytes(), Math.max(150, maxDimension), quality);
        String optimizedKey = storageService.store("photos/optimized", "jpg", optimized.optimizedBytes());

        // Deactivate previous active photos without deleting originals
        List<UserPhoto> existing = userPhotoRepository.findByUserIdOrderByCreatedAtDesc(userId);
        for (UserPhoto old : existing) {
            if (old.isActive()) {
                old.setActive(false);
                userPhotoRepository.save(old);
            }
        }

        UserPhoto photo = new UserPhoto();
        photo.setUserId(userId);
        photo.setOriginalFilename(validated.originalFilename());
        photo.setOriginalStorageKey(originalKey);
        photo.setOriginalContentType(validated.contentType());
        photo.setOriginalSizeBytes(validated.bytes().length);
        photo.setOriginalWidth(optimized.originalWidth());
        photo.setOriginalHeight(optimized.originalHeight());
        photo.setOptimizedStorageKey(optimizedKey);
        photo.setOptimizedContentType(optimized.contentType());
        photo.setOptimizedSizeBytes((long) optimized.optimizedBytes().length);
        photo.setOptimizedWidth(optimized.optimizedWidth());
        photo.setOptimizedHeight(optimized.optimizedHeight());
        photo.setChecksumSha256(checksum);
        photo.setActive(true);

        UserPhoto saved = userPhotoRepository.save(photo);
        auditService.record(userId, userEmail, "PHOTO_UPLOAD", "UserPhoto", saved.getId(), "SUCCESS",
                "Original=" + saved.getOriginalSizeBytes() + "B, Optimized=" + saved.getOptimizedSizeBytes() + "B");
        return saved;
    }

    public List<UserPhoto> listPhotos(String userId) {
        return userPhotoRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public UserPhoto getPhoto(String userId, String photoId) {
        return userPhotoRepository.findByIdAndUserId(photoId, userId)
                .orElseThrow(() -> ApiException.notFound("Photo not found"));
    }

    public byte[] loadPhotoBytes(String userId, String photoId, boolean optimized) {
        UserPhoto photo = getPhoto(userId, photoId);
        String key = (optimized && photo.getOptimizedStorageKey() != null)
                ? photo.getOptimizedStorageKey()
                : photo.getOriginalStorageKey();
        return storageService.load(key);
    }

    // === Education ===
    public List<EducationRecord> listEducation(String userId) {
        return educationRepository.findByUserIdOrderByPassingYearDesc(userId);
    }

    @Transactional
    public EducationRecord createEducation(String userId, EducationRequest req) {
        EducationRecord rec = new EducationRecord();
        rec.setUserId(userId);
        applyEducation(rec, req);
        return educationRepository.save(rec);
    }

    @Transactional
    public EducationRecord updateEducation(String userId, String id, EducationRequest req) {
        EducationRecord rec = educationRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Education record not found"));
        applyEducation(rec, req);
        rec.setUpdatedAt(Instant.now());
        return educationRepository.save(rec);
    }

    @Transactional
    public void deleteEducation(String userId, String id) {
        EducationRecord rec = educationRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Education record not found"));
        educationRepository.delete(rec);
    }

    private void applyEducation(EducationRecord rec, EducationRequest req) {
        rec.setQualification(req.qualification());
        rec.setInstitution(req.institution());
        rec.setBoardOrUniversity(req.boardOrUniversity());
        rec.setFieldOfStudy(req.fieldOfStudy());
        rec.setStartYear(req.startYear());
        rec.setPassingYear(req.passingYear());
        rec.setGradeType(req.gradeType() != null && !req.gradeType().isBlank() ? req.gradeType() : "PERCENTAGE");
        rec.setMarksValue(req.marksValue());
        rec.setLocation(req.location());
        rec.setAchievements(req.achievements());
    }

    // === Experience ===
    public List<ExperienceRecord> listExperience(String userId) {
        return experienceRepository.findByUserIdOrderByStartDateDesc(userId);
    }

    @Transactional
    public ExperienceRecord createExperience(String userId, ExperienceRequest req) {
        ExperienceRecord rec = new ExperienceRecord();
        rec.setUserId(userId);
        applyExperience(rec, req);
        return experienceRepository.save(rec);
    }

    @Transactional
    public ExperienceRecord updateExperience(String userId, String id, ExperienceRequest req) {
        ExperienceRecord rec = experienceRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Experience record not found"));
        applyExperience(rec, req);
        rec.setUpdatedAt(Instant.now());
        return experienceRepository.save(rec);
    }

    @Transactional
    public void deleteExperience(String userId, String id) {
        ExperienceRecord rec = experienceRepository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> ApiException.notFound("Experience record not found"));
        experienceRepository.delete(rec);
    }

    private void applyExperience(ExperienceRecord rec, ExperienceRequest req) {
        rec.setRecordType(req.recordType() != null ? req.recordType() : ExperienceRecordType.EMPLOYMENT);
        rec.setOrganization(req.organization());
        rec.setDesignationOrRole(req.designationOrRole());
        rec.setLocation(req.location());
        rec.setStartDate(req.startDate());
        rec.setEndDate(req.currentlyWorking() ? null : req.endDate());
        rec.setCurrentlyWorking(req.currentlyWorking());
        rec.setResponsibilities(req.responsibilities());
        rec.setTechnologies(req.technologies());
        rec.setProjectUrl(req.projectUrl());
    }

    public record PersonalDetailsRequest(
            @jakarta.validation.constraints.NotBlank String fullName,
            @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Email String email,
            String mobile,
            String alternatePhone,
            LocalDate dateOfBirth,
            String gender,
            String currentCity,
            String preferredLocations,
            String address,
            String linkedinUrl,
            String githubUrl,
            String portfolioUrl,
            String currentCtc,
            String expectedCtc,
            String noticePeriod,
            Integer totalExperienceMonths,
            String nationality,
            String customFieldsJson
    ) {}

    public record EducationRequest(
            @jakarta.validation.constraints.NotBlank String qualification,
            @jakarta.validation.constraints.NotBlank String institution,
            String boardOrUniversity,
            String fieldOfStudy,
            Integer startYear,
            Integer passingYear,
            String gradeType,
            @jakarta.validation.constraints.NotBlank String marksValue,
            String location,
            String achievements
    ) {}

    public record ExperienceRequest(
            ExperienceRecordType recordType,
            @jakarta.validation.constraints.NotBlank String organization,
            @jakarta.validation.constraints.NotBlank String designationOrRole,
            String location,
            LocalDate startDate,
            LocalDate endDate,
            boolean currentlyWorking,
            String responsibilities,
            String technologies,
            String projectUrl
    ) {}
}
