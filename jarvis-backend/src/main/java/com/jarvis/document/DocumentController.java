package com.jarvis.document;

import com.jarvis.auth.JarvisUserPrincipal;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    public record CreateVariantRequest(
            String desiredFilename,
            Integer targetMaxSizeKb,
            Integer maxImageDimension,
            boolean compress,
            String applicationId
    ) {}

    @GetMapping
    public List<Document> list(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @RequestParam(defaultValue = "false") boolean includeArchived) {
        return documentService.listUserDocuments(principal.getUserId(), includeArchived);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Document upload(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "documentType", defaultValue = "RESUME") DocumentType documentType,
            @RequestParam(value = "notes", required = false) String notes,
            @RequestParam(value = "parentDocumentId", required = false) String parentDocumentId) {
        return documentService.uploadDocument(
                principal.getUserId(), principal.getEmail(), file, documentType, notes, parentDocumentId);
    }

    @GetMapping("/{id}")
    public Document get(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        return documentService.getUserDocument(principal.getUserId(), id);
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> downloadOriginal(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        Document doc = documentService.getUserDocument(principal.getUserId(), id);
        byte[] bytes = documentService.downloadOriginalBytes(principal.getUserId(), id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(doc.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(doc.getOriginalFilename(), StandardCharsets.UTF_8).build().toString())
                .body(bytes);
    }

    @PostMapping("/{id}/variants")
    public DocumentVariant createVariant(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @RequestBody CreateVariantRequest req) {
        return documentService.createApplicationCopy(
                principal.getUserId(),
                principal.getEmail(),
                id,
                req.desiredFilename(),
                req.targetMaxSizeKb(),
                req.maxImageDimension(),
                req.compress(),
                req.applicationId()
        );
    }

    @GetMapping("/{id}/variants")
    public List<DocumentVariant> listDocumentVariants(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id) {
        return documentService.listVariantsForDocument(principal.getUserId(), id);
    }

    @GetMapping("/variants")
    public List<DocumentVariant> listAllVariants(@AuthenticationPrincipal JarvisUserPrincipal principal) {
        return documentService.listUserVariants(principal.getUserId());
    }

    @GetMapping("/variants/{variantId}/download")
    public ResponseEntity<byte[]> downloadVariant(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String variantId) {
        DocumentVariant variant = documentService.getUserVariant(principal.getUserId(), variantId);
        byte[] bytes = documentService.downloadVariantBytes(principal.getUserId(), variantId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(variant.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(variant.getGeneratedFilename(), StandardCharsets.UTF_8).build().toString())
                .body(bytes);
    }

    @PatchMapping("/{id}/archive")
    public Document setArchived(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @RequestParam(defaultValue = "true") boolean archived) {
        return documentService.archiveDocument(principal.getUserId(), id, archived);
    }

    @PatchMapping("/{id}/type")
    public Document updateType(
            @AuthenticationPrincipal JarvisUserPrincipal principal,
            @PathVariable String id,
            @RequestParam("documentType") DocumentType documentType) {
        return documentService.updateDocumentType(principal.getUserId(), principal.getEmail(), id, documentType);
    }
}
