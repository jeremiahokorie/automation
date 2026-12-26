package com.automation.core.lands.service.serviceImpl;

import com.automation.core.global.exception.ApiException;
import com.automation.core.global.exception.ResourceNotFoundException;
import com.automation.core.lands.enums.LandDocumentOwner;
import com.automation.core.lands.model.CustomaryAllocationApplication;
import com.automation.core.lands.model.LandDocument;
import com.automation.core.lands.repository.LandDocumentRepository;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.BiConsumer;

/**
 * Stores and serves the documents of customary land applications. Files are checked by their first bytes (PDF,
 * JPG or PNG) and size before anything is saved.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LandDocumentService {

    /** Same as spring.servlet.multipart.max-file-size, so the limit is the same however the file arrives. */
    public static final long MAX_BYTES = 1024 * 1024;

    /** A customary document: its name in the API, the names the portal may also send, and where its URL goes. */
    public record CustomaryField(String name, String label, BiConsumer<CustomaryAllocationApplication, String> setter,
                                 Set<String> aliases) {
    }

    public static final List<CustomaryField> CUSTOMARY_FIELDS = List.of(
            new CustomaryField("passportPhoto", "Passport photograph", CustomaryAllocationApplication::setPassportPhoto, Set.of("passport_photos")),
            new CustomaryField("taxClearance", "Tax clearance", CustomaryAllocationApplication::setTaxClearance, Set.of("tax_clearances")),
            new CustomaryField("affidavit", "Affidavit", CustomaryAllocationApplication::setAffidavit, Set.of("affidavits")),
            new CustomaryField("communityConsentLetter", "Community consent letter", CustomaryAllocationApplication::setCommunityConsentLetter, Set.of("community_consent_letters")),
            new CustomaryField("developmentSketch", "Development sketch", CustomaryAllocationApplication::setDevelopmentSketch, Set.of("development_sketches")));

    private static final byte[] PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    private final LandDocumentRepository repository;

    /** The customary document sent under this part name, or empty if the name is not one. */
    public static Optional<CustomaryField> customaryField(String name) {
        return CUSTOMARY_FIELDS.stream()
                .filter(f -> f.name().equals(name) || f.aliases().contains(name))
                .findFirst();
    }

    /** A 400 naming the document types this application takes. */
    public static ApiException unknownCustomaryField(String name) {
        return new ApiException(HttpStatus.BAD_REQUEST, "'" + name + "' is not a customary land document. Send "
                + String.join(", ", CUSTOMARY_FIELDS.stream().map(CustomaryField::name).toList()) + ".");
    }

    /**
     * Checks a file without saving it, so a bad file is refused before the application is saved.
     *
     * @return the file's bytes and detected type
     */
    public Checked check(CustomaryField field, MultipartFile file) {
        return checkFile(field.label(), file);
    }

    /**
     * Checks any uploaded document by its first bytes (PDF, JPG or PNG) and size; {@code label} names it in the
     * error. Also used by other domains that store documents in the database.
     */
    public static Checked checkFile(String label, MultipartFile file) {
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, label + " must be 1 MB or smaller.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Could not read the " + label.toLowerCase(Locale.ROOT) + ". Please try again.");
        }
        String type = detect(bytes);
        if (type == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, label + " must be a PDF, JPG or PNG file.");
        }
        return new Checked(bytes, type);
    }

    public record Checked(byte[] bytes, String contentType) {
    }

    /** Saves (or replaces) the document and points the application at it. Call inside the application's transaction. */
    public void storeCustomary(CustomaryAllocationApplication application, CustomaryField field, MultipartFile file, Checked checked) {
        LandDocument document = repository.findByOwnerTypeAndApplicationIdAndFieldName(LandDocumentOwner.CUSTOMARY, application.getId(), field.name())
                .orElseGet(LandDocument::new);
        document.setOwnerType(LandDocumentOwner.CUSTOMARY);
        document.setApplicationId(application.getId());
        document.setFieldName(field.name());
        document.setFileName(fileName(file));
        document.setContentType(checked.contentType());
        document.setSize(checked.bytes().length);
        document.setContent(checked.bytes());
        document.setUploadedAt(LocalDateTime.now());
        document.setUploadedBy(SecurityUtils.getCurrentUserEmail());
        repository.save(document);
        field.setter().accept(application, customaryUrl(application.getId(), field.name()));
        log.info("Customary application {}: {} uploaded by {} ({}, {} bytes)", application.getId(), field.name(),
                SecurityUtils.getCurrentUserEmail(), checked.contentType(), checked.bytes().length);
    }

    /** A customary document, for its applicant or for staff who see everyone's applications. */
    public LandDocument customaryDocument(CustomaryAllocationApplication application, String fieldName) {
        CustomaryField field = customaryField(fieldName).orElseThrow(() -> new ResourceNotFoundException("Document not found"));
        boolean owner = application.getCreatedBy() != null
                && application.getCreatedBy().getEmail().equalsIgnoreCase(SecurityUtils.getCurrentUserEmail());
        if (!owner && !SecurityUtils.canViewAllApplications()) {
            throw new AccessDeniedException("You can only open documents of your own application");
        }
        return repository.findByOwnerTypeAndApplicationIdAndFieldName(LandDocumentOwner.CUSTOMARY, application.getId(), field.name())
                .orElseThrow(() -> new ResourceNotFoundException(field.label() + " has not been uploaded"));
    }

    public static String customaryUrl(Long applicationId, String fieldName) {
        return "/api/land/customary/" + applicationId + "/documents/" + fieldName;
    }

    static String detect(byte[] bytes) {
        if (startsWith(bytes, PDF)) return "application/pdf";
        if (startsWith(bytes, PNG)) return "image/png";
        if (startsWith(bytes, JPEG)) return "image/jpeg";
        return null;
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        return bytes.length >= prefix.length && Arrays.equals(bytes, 0, prefix.length, prefix, 0, prefix.length);
    }

    /** The name without any folder, at most 255 characters. */
    public static String fileName(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank()) {
            return null;
        }
        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1).trim();
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }
}
