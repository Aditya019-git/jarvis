package com.jarvis.document;

import com.jarvis.common.ApiException;
import com.jarvis.common.AuditService;
import com.jarvis.common.EncryptionService;
import com.jarvis.common.RateLimiterService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final DocumentVariantRepository variantRepository;
    private final FileStorageService storageService;
    private final DocumentProcessingService processingService;
    private final EncryptionService encryptionService;
    private final RateLimiterService rateLimiter;
    private final AuditService auditService;

    public DocumentService(
            DocumentRepository documentRepository,
            DocumentVariantRepository variantRepository,
            FileStorageService storageService,
            DocumentProcessingService processingService,
            EncryptionService encryptionService,
            RateLimiterService rateLimiter,
            AuditService auditService) {
        this.documentRepository = documentRepository;
        this.variantRepository = variantRepository;
        this.storageService = storageService;
        this.processingService = processingService;
        this.encryptionService = encryptionService;
        this.rateLimiter = rateLimiter;
        this.auditService = auditService;
    }

    public List<Document> listUserDocuments(String userId, boolean includeArchived) {
        return includeArchived
                ? documentRepository.findByUserIdOrderByCreatedAtDesc(userId)
                : documentRepository.findByUserIdAndArchivedFalseOrderByCreatedAtDesc(userId);
    }

    public Document getUserDocument(String userId, String documentId) {
        return documentRepository.findByIdAndUserId(documentId, userId)
                .orElseThrow(() -> ApiException.notFound("Document not found"));
    }

    @Transactional
    public Document uploadDocument(
            String userId,
            String userEmail,
            MultipartFile file,
            DocumentType documentType,
            String notes,
            String parentDocumentId) {
        rateLimiter.checkLimit("upload:" + userId, 30, 60);
        DocumentProcessingService.ValidatedFile validated = processingService.validateUpload(file, false);

        int versionNumber = 1;
        String resolvedParentId = null;
        if (parentDocumentId != null && !parentDocumentId.isBlank()) {
            Document parent = getUserDocument(userId, parentDocumentId);
            versionNumber = parent.getVersionNumber() + 1;
            resolvedParentId = parent.getId();
        }

        String storageKey = storageService.store("documents", validated.extension(), validated.bytes());
        String checksum = encryptionService.sha256Hex(validated.bytes());

        Document doc = new Document();
        doc.setUserId(userId);
        doc.setOriginalFilename(validated.originalFilename());
        doc.setStorageKey(storageKey);
        doc.setDocumentType(documentType != null ? documentType : DocumentType.RESUME);
        doc.setContentType(validated.contentType());
        doc.setSizeBytes(validated.bytes().length);
        doc.setChecksumSha256(checksum);
        doc.setVersionNumber(versionNumber);
        doc.setParentDocumentId(resolvedParentId);
        doc.setNotes(notes);
        Document saved = documentRepository.save(doc);

        auditService.record(userId, userEmail, "DOCUMENT_UPLOAD", "Document", saved.getId(), "SUCCESS",
                "Uploaded " + saved.getDocumentType() + " (" + saved.getSizeBytes() + " bytes)");
        return saved;
    }

    /**
     * FR-025..FR-029, AC-004: Create an application-specific renamed/compressed copy without ever altering the original upload.
     */
    @Transactional
    public DocumentVariant createApplicationCopy(
            String userId,
            String userEmail,
            String sourceDocumentId,
            String desiredFilename,
            Integer targetMaxSizeKb,
            Integer maxImageDimension,
            boolean compress,
            String applicationId) {
        Document original = getUserDocument(userId, sourceDocumentId);
        byte[] originalBytes = storageService.load(original.getStorageKey());
        String origExt = processingService.extractExtension(original.getOriginalFilename());

        DocumentProcessingService.CompressionResult processed;
        if (compress || (targetMaxSizeKb != null && targetMaxSizeKb > 0)) {
            processed = processingService.processVariantBytes(
                    originalBytes, original.getContentType(), origExt, targetMaxSizeKb, maxImageDimension);
        } else {
            processed = new DocumentProcessingService.CompressionResult(
                    originalBytes, original.getContentType(), false, true, "READY",
                    "Application-specific renamed copy created without modifying original.");
        }

        String outExt = "image/jpeg".equals(processed.contentType()) ? "jpg" : origExt;
        String finalName = buildVariantFilename(original.getOriginalFilename(), desiredFilename, outExt);
        String variantKey = storageService.store("variants", outExt, processed.bytes());
        String checksum = encryptionService.sha256Hex(processed.bytes());

        DocumentVariant variant = new DocumentVariant();
        variant.setUserId(userId);
        variant.setSourceDocumentId(original.getId());
        variant.setApplicationId(applicationId);
        variant.setGeneratedFilename(finalName);
        variant.setStorageKey(variantKey);
        variant.setContentType(processed.contentType());
        variant.setSizeBytes(processed.bytes().length);
        variant.setChecksumSha256(checksum);
        variant.setTargetMaxSizeKb(targetMaxSizeKb);
        variant.setCompressionApplied(processed.compressionApplied());
        variant.setReadabilityVerified(processed.readabilityVerified());
        variant.setProcessingStatus(processed.status());
        variant.setProcessingNotes(processed.notes());

        DocumentVariant saved = variantRepository.save(variant);
        auditService.record(userId, userEmail, "DOCUMENT_VARIANT_CREATED", "DocumentVariant", saved.getId(),
                saved.getProcessingStatus(),
                "Source=" + original.getId() + ", generated=" + saved.getGeneratedFilename() + ", bytes=" + saved.getSizeBytes());
        return saved;
    }

    public List<DocumentVariant> listUserVariants(String userId) {
        return variantRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    public List<DocumentVariant> listVariantsForDocument(String userId, String sourceDocumentId) {
        getUserDocument(userId, sourceDocumentId);
        return variantRepository.findBySourceDocumentIdAndUserIdOrderByCreatedAtDesc(sourceDocumentId, userId);
    }

    public DocumentVariant getUserVariant(String userId, String variantId) {
        return variantRepository.findByIdAndUserId(variantId, userId)
                .orElseThrow(() -> ApiException.notFound("Document variant not found"));
    }

    public byte[] downloadOriginalBytes(String userId, String documentId) {
        Document doc = getUserDocument(userId, documentId);
        return storageService.load(doc.getStorageKey());
    }

    public byte[] downloadVariantBytes(String userId, String variantId) {
        DocumentVariant variant = getUserVariant(userId, variantId);
        return storageService.load(variant.getStorageKey());
    }

    @Transactional
    public Document archiveDocument(String userId, String documentId, boolean archived) {
        Document doc = getUserDocument(userId, documentId);
        doc.setArchived(archived);
        return documentRepository.save(doc);
    }

    /**
     * Reclassify document category metadata (e.g., RESUME, CERTIFICATE, COVER_LETTER)
     * without ever modifying the immutable original file bytes or filename (BR-007).
     */
    @Transactional
    public Document updateDocumentType(String userId, String userEmail, String documentId, DocumentType documentType) {
        if (documentType == null) {
            throw ApiException.badRequest("Document category is required");
        }
        Document doc = getUserDocument(userId, documentId);
        DocumentType previous = doc.getDocumentType();
        doc.setDocumentType(documentType);
        Document saved = documentRepository.save(doc);
        auditService.record(userId, userEmail, "DOCUMENT_TYPE_UPDATED", "Document", saved.getId(), "SUCCESS",
                "Category changed from " + previous + " to " + documentType + " for " + saved.getOriginalFilename());
        return saved;
    }

    private String buildVariantFilename(String originalFilename, String desiredFilename, String outExt) {
        String base = (desiredFilename != null && !desiredFilename.isBlank())
                ? processingService.sanitizeFilename(desiredFilename)
                : "Copy_" + originalFilename;
        String currentExt = processingService.extractExtension(base);
        if (!outExt.isBlank() && !outExt.equalsIgnoreCase(currentExt)) {
            if (!currentExt.isBlank()) {
                base = base.substring(0, base.lastIndexOf('.'));
            }
            base = base + "." + outExt;
        }
        return base;
    }
}
