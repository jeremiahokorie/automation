package com.automation.core.settings.service;

import com.automation.core.basepa.model.EnvironmentApplication;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.global.exception.ApiException;
import com.automation.core.settings.dto.request.UpdateSignatoryRequest;
import com.automation.core.settings.dto.response.SignatoryResponse;
import com.automation.core.settings.enums.SignatoryKey;
import com.automation.core.settings.model.PermitSignatory;
import com.automation.core.settings.model.PermitSignatureImage;
import com.automation.core.settings.repository.PermitSignatoryRepository;
import com.automation.core.settings.repository.PermitSignatureImageRepository;
import com.automation.util.PermitSignature;
import com.automation.util.PermitUtil;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * The authorities that sign permits and licences: the title, name and signature image printed in each permit's
 * signature block. Global admins manage them; permit generation reads them through {@link #signatureFor}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SignatoryService {

    public static final long MAX_SIGNATURE_BYTES = 512 * 1024;
    public static final int MAX_TEXT = 120;

    static final String NOT_FOUND = "Signatory not found";
    static final String TITLE_REQUIRED = "Enter the title printed under the signature";
    static final String TITLE_TOO_LONG = "The title must be 120 characters or fewer";
    static final String NAME_TOO_LONG = "The name must be 120 characters or fewer";
    static final String WRONG_TYPE = "Choose a PNG or JPG image of the signature.";
    static final String TOO_LARGE = "The signature must be 512 KB or smaller.";
    static final String UNREADABLE = "The signature image could not be read.";
    static final String NO_SIGNATURE = "No signature has been uploaded";
    static final String TOO_MANY_PIXELS = "The signature image must be 4000 by 4000 pixels or smaller.";
    static final int MAX_PIXELS = 4000;

    private static final Set<ImageType> ALLOWED = EnumSet.of(ImageType.PNG, ImageType.JPEG);

    private final PermitSignatoryRepository signatories;
    private final PermitSignatureImageRepository images;
    private final SettingsEditor editor;

    /** The uploaded image with its content type. */
    public record SignatureImage(String contentType, byte[] content) {
    }

    @Transactional(readOnly = true)
    public List<SignatoryResponse> list() {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        Map<SignatoryKey, PermitSignatory> saved = new EnumMap<>(SignatoryKey.class);
        signatories.findAll().forEach(s -> saved.put(s.getKey(), s));
        // Enum order is the order of the table the portal shows; a missing row (start-up has not run) shows defaults
        return Arrays.stream(SignatoryKey.values())
                .map(key -> toResponse(saved.getOrDefault(key, new PermitSignatory(key))))
                .toList();
    }

    @Transactional
    public SignatoryResponse update(String keyText, UpdateSignatoryRequest request) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        SignatoryKey key = keyOf(keyText);
        String title = request == null || request.title() == null ? "" : request.title().trim();
        if (title.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, TITLE_REQUIRED);
        }
        if (title.length() > MAX_TEXT) {
            throw new ApiException(HttpStatus.BAD_REQUEST, TITLE_TOO_LONG);
        }
        String name = request.name() == null || request.name().isBlank() ? null : request.name().trim();
        if (name != null && name.length() > MAX_TEXT) {
            throw new ApiException(HttpStatus.BAD_REQUEST, NAME_TOO_LONG);
        }

        PermitSignatory signatory = find(key);
        List<String> changed = new ArrayList<>();
        if (!title.equals(signatory.getTitle())) {
            changed.add("title \"" + signatory.getTitle() + "\" -> \"" + title + "\"");
            signatory.setTitle(title);
        }
        if (!Objects.equals(name, signatory.getName())) {
            changed.add("name \"" + Objects.toString(signatory.getName(), "") + "\" -> \"" + Objects.toString(name, "") + "\"");
            signatory.setName(name);
        }
        if (!changed.isEmpty()) {
            touch(signatory);
            signatories.save(signatory);
            log.info("Signatory {} changed by {}: {}", key, editor.email(), String.join(", ", changed));
        }
        return toResponse(signatory);
    }

    @Transactional
    public SignatoryResponse upload(String keyText, MultipartFile file) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        SignatoryKey key = keyOf(keyText);
        if (file != null && file.getSize() > MAX_SIGNATURE_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, TOO_LARGE);
        }
        byte[] bytes = read(file);
        if (bytes.length > MAX_SIGNATURE_BYTES) {
            throw new ApiException(HttpStatus.BAD_REQUEST, TOO_LARGE);
        }
        ImageType type = ImageType.detect(bytes).filter(ALLOWED::contains)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, WRONG_TYPE));
        checkDecodes(bytes);

        PermitSignatory signatory = find(key);
        boolean replaced = signatory.hasSignature();
        images.save(new PermitSignatureImage(key, bytes));
        signatory.setSignatureContentType(type.contentType());
        signatory.setSignatureVersion(signatory.getSignatureVersion() + 1);
        touch(signatory);
        signatories.save(signatory);
        log.info("Signatory {} signature {} by {} ({}, {} bytes)", key, replaced ? "replaced" : "uploaded",
                editor.email(), type.contentType(), bytes.length);
        return toResponse(signatory);
    }

    @Transactional
    public SignatoryResponse deleteSignature(String keyText) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        SignatoryKey key = keyOf(keyText);
        PermitSignatory signatory = find(key);
        if (signatory.hasSignature() || images.existsById(key)) {
            images.deleteById(key);
            // The version is kept, so a later upload never gets a URL used before
            signatory.setSignatureContentType(null);
            touch(signatory);
            signatories.save(signatory);
            log.info("Signatory {} signature removed by {}", key, editor.email());
        }
        return toResponse(signatory);
    }

    @Transactional(readOnly = true)
    public SignatureImage image(String keyText) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        SignatoryKey key = keyOf(keyText);
        PermitSignatory signatory = signatories.findById(key).filter(PermitSignatory::hasSignature)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, NO_SIGNATURE));
        return images.findById(key)
                .map(image -> new SignatureImage(signatory.getSignatureContentType(), image.getContent()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, NO_SIGNATURE));
    }

    /** A permit of this authority built exactly as a real one, for made-up holder details, stamped SAMPLE. */
    @Transactional(readOnly = true)
    public byte[] sample(String keyText) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        SignatoryKey key = keyOf(keyText);
        PermitSignature signature = signatureFor(key);
        LocalDate today = LocalDate.now();
        String reference = "PREVIEW-000000";
        byte[] pdf = switch (key) {
            case COMMERCE -> {
                BusinessRegistration business = new BusinessRegistration();
                business.setBusinessName("Sample Trading Enterprises");
                business.setBusinessNumber("BN-000000");
                business.setOwnerName("Sample Applicant");
                business.setAddress("1 Sample Street");
                yield PermitUtil.generateBusinessPremisesPermit(business, reference, today, signature);
            }
            case ENVIRONMENT -> PermitUtil.generateEnvironmentPermit(EnvironmentApplication.builder()
                    .applicantName("Sample Industries Limited")
                    .contactPerson("Sample Applicant")
                    .industryType("Sample industry")
                    .address("1 Sample Street")
                    .build(), reference, today, signature);
            default -> {
                String document = key.documents().get(0);
                Map<String, String> details = new LinkedHashMap<>();
                details.put("Applicant", "Sample Applicant");
                details.put("Address", "1 Sample Street");
                yield PermitUtil.generateLicence("ABIA STATE " + key.ministry().toUpperCase(Locale.ENGLISH),
                        document.toUpperCase(Locale.ENGLISH), reference, "Sample Holder",
                        "has been granted this " + document + ". This is a sample and is not valid.", details, today, signature);
            }
        };
        try {
            return PermitUtil.stamp(pdf, "SAMPLE");
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "The sample permit could not be generated");
        }
    }

    /**
     * What the signature block of this authority's permits prints. Read each time a permit PDF is generated (on
     * approval, or when a lost PDF is rebuilt), so a later change shows on every permit generated after it.
     * Already generated PDFs are not changed: nothing about the signatory is stored with them.
     *
     * @return null when the authority has no saved signatory, so the permit keeps its default title and no image
     */
    @Transactional(readOnly = true)
    public PermitSignature signatureFor(SignatoryKey key) {
        if (key == null) {
            return null;
        }
        return signatories.findById(key).map(s -> new PermitSignature(s.getTitle(), s.getName(),
                s.hasSignature() ? images.findById(key).map(PermitSignatureImage::getContent).orElse(null) : null)).orElse(null);
    }

    /** {@link #signatureFor} for a ministry as {@code PermitUtil.generateLicence} names it, e.g. "ABIA STATE MINISTRY OF HEALTH". */
    @Transactional(readOnly = true)
    public PermitSignature signatureForMinistry(String ministry) {
        return SignatoryKey.forMinistry(ministry).map(this::signatureFor).orElse(null);
    }

    private PermitSignatory find(SignatoryKey key) {
        return signatories.findById(key).orElseGet(() -> new PermitSignatory(key));
    }

    private void touch(PermitSignatory signatory) {
        signatory.setUpdatedAt(LocalDateTime.now());
        signatory.setUpdatedBy(editor.email());
    }

    private static SignatoryKey keyOf(String key) {
        return SignatoryKey.parse(key).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, NOT_FOUND));
    }

    /**
     * Both the JDK and iText, which draws it, must be able to read the whole image. The size is read from the header
     * first, so a small file claiming a huge image is refused before it is decoded.
     */
    private static void checkDecodes(byte[] bytes) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, UNREADABLE);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, UNREADABLE);
                }
                if (width > MAX_PIXELS || height > MAX_PIXELS) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, TOO_MANY_PIXELS);
                }
                if (reader.read(0) == null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, UNREADABLE);
                }
            } finally {
                reader.dispose();
            }
            com.itextpdf.text.Image.getInstance(bytes);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, UNREADABLE);
        }
    }

    private static byte[] read(MultipartFile file) {
        if (file == null) {
            return new byte[0];
        }
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Could not read the uploaded file. Please try again.");
        }
    }

    private static SignatoryResponse toResponse(PermitSignatory s) {
        String url = s.hasSignature() ? "/api/settings/signatories/" + s.getKey().name() + "/signature?v=" + s.getSignatureVersion() : null;
        return new SignatoryResponse(s.getKey(), s.getKey().ministry(), s.getTitle(), s.getName(), url,
                s.getKey().documents(),
                s.getUpdatedAt() == null ? null : s.getUpdatedAt().truncatedTo(ChronoUnit.SECONDS), s.getUpdatedBy());
    }
}
