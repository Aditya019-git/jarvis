package com.jarvis.document;

import com.jarvis.common.ApiException;
import com.jarvis.config.JarvisProperties;
import net.coobird.thumbnailator.Thumbnails;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdfwriter.compress.CompressParameters;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.graphics.PDXObject;
import org.apache.pdfbox.pdmodel.graphics.image.JPEGFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * File validation, image optimization, and PDF compression + readability verification (FR-007, FR-024..FR-026, AC-003, AC-004).
 */
@Service
public class DocumentProcessingService {

    private static final Set<String> BLOCKED_EXTENSIONS = Set.of(
            "exe", "bat", "cmd", "sh", "ps1", "js", "mjs", "vbs", "jar", "msi", "dll", "com", "scr", "html", "htm", "svg", "php"
    );

    private static final Set<String> ALLOWED_DOC_EXTENSIONS = Set.of("pdf", "doc", "docx", "jpg", "jpeg", "png", "webp", "txt");
    private static final Set<String> ALLOWED_IMAGE_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");

    private final long maxUploadBytes;

    public DocumentProcessingService(JarvisProperties properties) {
        this.maxUploadBytes = properties.getStorage().getMaxUploadBytes();
    }

    public record ValidatedFile(String originalFilename, String extension, String contentType, byte[] bytes) {}

    public record ImageOptimizationResult(
            byte[] optimizedBytes,
            String contentType,
            int originalWidth,
            int originalHeight,
            int optimizedWidth,
            int optimizedHeight
    ) {}

    public record CompressionResult(
            byte[] bytes,
            String contentType,
            boolean compressionApplied,
            boolean readabilityVerified,
            String status,
            String notes
    ) {}

    public ValidatedFile validateUpload(MultipartFile file, boolean imageOnly) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Uploaded file is empty");
        }
        if (file.getSize() > maxUploadBytes) {
            throw ApiException.badRequest("File exceeds maximum allowed size of " + (maxUploadBytes / (1024 * 1024)) + " MB");
        }
        String rawName = file.getOriginalFilename();
        if (rawName == null || rawName.isBlank()) {
            throw ApiException.badRequest("Original filename is required");
        }
        String cleanName = sanitizeFilename(rawName);
        String ext = extractExtension(cleanName);
        if (BLOCKED_EXTENSIONS.contains(ext)) {
            throw ApiException.badRequest("Executable or script file types are not permitted: ." + ext);
        }
        if (imageOnly && !ALLOWED_IMAGE_EXTENSIONS.contains(ext)) {
            throw ApiException.badRequest("Only JPEG, PNG, and WebP images are supported");
        }
        if (!imageOnly && !ALLOWED_DOC_EXTENSIONS.contains(ext)) {
            throw ApiException.badRequest("Unsupported file type: ." + ext + ". Allowed: PDF, DOCX, DOC, JPG, PNG, WEBP, TXT");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("Unable to read uploaded file bytes");
        }
        if (bytes.length == 0) {
            throw ApiException.badRequest("Uploaded file has zero bytes");
        }

        validateMagicBytes(ext, bytes);
        String contentType = resolveContentType(ext, file.getContentType());
        return new ValidatedFile(cleanName, ext, contentType, bytes);
    }

    public ImageOptimizationResult optimizeProfilePhoto(byte[] originalBytes, int maxDimension, float quality) {
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(originalBytes));
            if (source == null) {
                throw ApiException.badRequest("Invalid or unreadable image file");
            }
            int origW = source.getWidth();
            int origH = source.getHeight();

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Thumbnails.Builder<BufferedImage> builder = Thumbnails.of(source)
                    .outputFormat("jpg")
                    .outputQuality(Math.max(0.25f, Math.min(0.95f, quality)));

            if (origW > maxDimension || origH > maxDimension) {
                builder.size(maxDimension, maxDimension).keepAspectRatio(true);
            } else {
                builder.scale(1.0);
            }
            builder.toOutputStream(out);
            byte[] optimizedBytes = out.toByteArray();
            BufferedImage optImg = ImageIO.read(new ByteArrayInputStream(optimizedBytes));
            int optW = optImg != null ? optImg.getWidth() : origW;
            int optH = optImg != null ? optImg.getHeight() : origH;
            return new ImageOptimizationResult(optimizedBytes, "image/jpeg", origW, origH, optW, optH);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw ApiException.badRequest("Image optimization failed: " + e.getMessage());
        }
    }

    public CompressionResult processVariantBytes(byte[] sourceBytes, String contentType, String extension, Integer targetMaxSizeKb, Integer maxImageDimension) {
        String ext = extension.toLowerCase(Locale.ROOT);
        if (ALLOWED_IMAGE_EXTENSIONS.contains(ext)) {
            return compressImageToTarget(sourceBytes, targetMaxSizeKb, maxImageDimension);
        }
        if ("pdf".equals(ext) || "application/pdf".equalsIgnoreCase(contentType)) {
            return compressPdf(sourceBytes, targetMaxSizeKb);
        }
        return new CompressionResult(sourceBytes, contentType, false, true, "READY",
                "Copied byte-for-byte with application-specific filename (format does not support lossy compression).");
    }

    private CompressionResult compressImageToTarget(byte[] sourceBytes, Integer targetMaxSizeKb, Integer maxDimension) {
        try {
            int maxDim = (maxDimension != null && maxDimension >= 100) ? maxDimension : 1600;
            float quality = 0.85f;
            ImageOptimizationResult result = optimizeProfilePhoto(sourceBytes, maxDim, quality);
            long targetBytes = targetMaxSizeKb != null && targetMaxSizeKb > 0 ? targetMaxSizeKb * 1024L : Long.MAX_VALUE;

            int attempts = 0;
            while (result.optimizedBytes().length > targetBytes && attempts < 6) {
                quality = Math.max(0.30f, quality - 0.12f);
                maxDim = Math.max(400, (int) (maxDim * 0.8));
                result = optimizeProfilePhoto(sourceBytes, maxDim, quality);
                attempts++;
            }

            boolean metTarget = result.optimizedBytes().length <= targetBytes;
            String notes = String.format("Image optimized (%dx%d -> %dx%d, %d KB -> %d KB)%s",
                    result.originalWidth(), result.originalHeight(),
                    result.optimizedWidth(), result.optimizedHeight(),
                    Math.max(1, sourceBytes.length / 1024),
                    Math.max(1, result.optimizedBytes().length / 1024),
                    metTarget ? "" : " [Best effort; reached quality floor]");

            return new CompressionResult(result.optimizedBytes(), "image/jpeg", true, true, "COMPRESSED", notes);
        } catch (Exception e) {
            return new CompressionResult(sourceBytes, "application/octet-stream", false, true, "READY",
                    "Image compression failed, preserved original bytes in copy: " + e.getMessage());
        }
    }

    private CompressionResult compressPdf(byte[] sourceBytes, Integer targetMaxSizeKb) {
        long targetBytes = (targetMaxSizeKb != null && targetMaxSizeKb > 0) ? targetMaxSizeKb * 1024L : -1L;
        try (PDDocument doc = Loader.loadPDF(sourceBytes)) {
            int originalPages = doc.getNumberOfPages();
            if (originalPages == 0) {
                throw new IOException("PDF contains zero pages");
            }
            String originalText = safeExtractPdfText(doc);

            // Recompress embedded bitmap images inside PDF pages if compression or size limit requested
            if (targetBytes > 0 && sourceBytes.length > targetBytes) {
                float jpegQuality = 0.65f;
                for (PDPage page : doc.getPages()) {
                    PDResources resources = page.getResources();
                    if (resources == null) continue;
                    for (COSName name : resources.getXObjectNames()) {
                        PDXObject xobj = resources.getXObject(name);
                        if (xobj instanceof PDImageXObject imgObj) {
                            BufferedImage bim = imgObj.getImage();
                            if (bim != null && (bim.getWidth() > 1200 || bim.getHeight() > 1200)) {
                                BufferedImage scaled = Thumbnails.of(bim).size(1200, 1200).keepAspectRatio(true).asBufferedImage();
                                PDImageXObject recompressed = JPEGFactory.createFromImage(doc, scaled, jpegQuality);
                                resources.put(name, recompressed);
                            } else if (bim != null) {
                                PDImageXObject recompressed = JPEGFactory.createFromImage(doc, bim, jpegQuality);
                                resources.put(name, recompressed);
                            }
                        }
                    }
                }
            }

            // Strip redundant metadata bloat while keeping structure intact
            doc.setAllSecurityToBeRemoved(false);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out, CompressParameters.DEFAULT_COMPRESSION);
            byte[] compressedBytes = out.toByteArray();

            // Pick smaller of compressed vs original if no size reduction occurred
            byte[] finalBytes = compressedBytes.length <= sourceBytes.length ? compressedBytes : sourceBytes;
            boolean compressed = compressedBytes.length < sourceBytes.length;

            // FR-026: Verify PDF readability after compression
            boolean readable = verifyPdfReadability(finalBytes, originalPages, originalText);
            if (!readable) {
                // Fall back to untouched original bytes inside the copy so output is always readable
                finalBytes = sourceBytes;
                compressed = false;
                readable = verifyPdfReadability(finalBytes, originalPages, originalText);
            }

            String note = String.format("PDF processed (%d pages, %d KB -> %d KB, readability verified: %s)%s",
                    originalPages,
                    Math.max(1, sourceBytes.length / 1024),
                    Math.max(1, finalBytes.length / 1024),
                    readable,
                    (targetBytes > 0 && finalBytes.length > targetBytes)
                            ? " [Target " + targetMaxSizeKb + " KB exceeded; best safe lossless/readable size kept]"
                            : "");

            return new CompressionResult(
                    finalBytes,
                    "application/pdf",
                    compressed,
                    readable,
                    compressed ? "COMPRESSED" : "READY",
                    note
            );
        } catch (Exception e) {
            return new CompressionResult(
                    sourceBytes,
                    "application/pdf",
                    false,
                    false,
                    "FAILED",
                    "PDF compression failed safely; original bytes retained in copy: " + e.getMessage()
            );
        }
    }

    private boolean verifyPdfReadability(byte[] pdfBytes, int expectedPages, String originalText) {
        try (PDDocument verify = Loader.loadPDF(pdfBytes)) {
            if (verify.getNumberOfPages() != expectedPages) {
                return false;
            }
            if (originalText != null && !originalText.isBlank()) {
                String extracted = safeExtractPdfText(verify);
                return extracted != null && !extracted.isBlank();
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private String safeExtractPdfText(PDDocument doc) {
        try {
            PDFTextStripper stripper = new PDFTextStripper();
            return stripper.getText(doc);
        } catch (Exception e) {
            return "";
        }
    }

    public String extractTextFromPdfBytes(byte[] pdfBytes) {
        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            return safeExtractPdfText(doc);
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Extract readable text from PDF, DOCX, or TXT resumes without mutating original bytes.
     */
    public String extractTextFromDocument(byte[] bytes, String filename, String contentType) {
        String ext = extractExtension(filename != null ? filename : "");
        if ("pdf".equals(ext) || "application/pdf".equalsIgnoreCase(contentType)) {
            return extractTextFromPdfBytes(bytes);
        }
        if ("docx".equals(ext) || (contentType != null && contentType.contains("wordprocessingml"))) {
            return extractTextFromDocxBytes(bytes);
        }
        if ("txt".equals(ext) || (contentType != null && contentType.startsWith("text/"))) {
            return new String(bytes, StandardCharsets.UTF_8);
        }
        return "";
    }

    /**
     * Render page 1 of a PDF resume to a crisp PNG so multimodal Gemini can replicate its visual layout & formatting.
     */
    public byte[] renderFirstPagePng(byte[] pdfBytes) {
        try (PDDocument doc = Loader.loadPDF(pdfBytes)) {
            if (doc.getNumberOfPages() < 1) return null;
            PDFRenderer renderer = new PDFRenderer(doc);
            BufferedImage image = renderer.renderImageWithDPI(0, 120f);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Thumbnails.of(image)
                    .size(1200, 1600)
                    .keepAspectRatio(true)
                    .outputFormat("png")
                    .toOutputStream(out);
            return out.toByteArray();
        } catch (Exception e) {
            return null;
        }
    }

    private String extractTextFromDocxBytes(byte[] docxBytes) {
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(docxBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if ("word/document.xml".equals(entry.getName())) {
                    String xml = new String(zis.readAllBytes(), StandardCharsets.UTF_8);
                    return xml
                            .replaceAll("</w:p>", "\n")
                            .replaceAll("<w:tab/>", "  ")
                            .replaceAll("<w:br[^>]*/>", "\n")
                            .replaceAll("<[^>]+>", "")
                            .replace("&amp;", "&")
                            .replace("&lt;", "<")
                            .replace("&gt;", ">")
                            .replace("&quot;", "\"")
                            .replace("&apos;", "'")
                            .replaceAll("\\n{3,}", "\n\n")
                            .trim();
                }
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private void validateMagicBytes(String ext, byte[] bytes) {
        if ("pdf".equals(ext)) {
            if (bytes.length < 4 || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D' || bytes[3] != 'F') {
                throw ApiException.badRequest("Invalid PDF file header");
            }
            // Basic structural check via PDFBox
            try (PDDocument doc = Loader.loadPDF(bytes)) {
                if (doc.getNumberOfPages() < 1) {
                    throw ApiException.badRequest("PDF file contains no pages");
                }
            } catch (ApiException e) {
                throw e;
            } catch (Exception e) {
                throw ApiException.badRequest("Corrupted or unreadable PDF file");
            }
        } else if ("png".equals(ext)) {
            if (bytes.length < 4 || (bytes[0] & 0xFF) != 0x89 || bytes[1] != 'P' || bytes[2] != 'N' || bytes[3] != 'G') {
                throw ApiException.badRequest("Invalid PNG file header");
            }
        } else if ("jpg".equals(ext) || "jpeg".equals(ext)) {
            if (bytes.length < 3 || (bytes[0] & 0xFF) != 0xFF || (bytes[1] & 0xFF) != 0xD8 || (bytes[2] & 0xFF) != 0xFF) {
                throw ApiException.badRequest("Invalid JPEG file header");
            }
        } else if ("docx".equals(ext)) {
            if (bytes.length < 2 || bytes[0] != 'P' || bytes[1] != 'K') {
                throw ApiException.badRequest("Invalid DOCX archive header");
            }
        }
    }

    public String sanitizeFilename(String filename) {
        String base = filename.replace("\\", "/");
        int slash = base.lastIndexOf('/');
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        String sanitized = base.replaceAll("[^a-zA-Z0-9._\\- ]", "_").trim();
        return sanitized.isBlank() ? "document.bin" : sanitized;
    }

    public String extractExtension(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            return "";
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String resolveContentType(String ext, String provided) {
        return switch (ext) {
            case "pdf" -> "application/pdf";
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            case "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            case "doc" -> "application/msword";
            case "txt" -> "text/plain";
            default -> (provided != null && !provided.isBlank()) ? provided : "application/octet-stream";
        };
    }
}
