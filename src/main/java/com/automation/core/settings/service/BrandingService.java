package com.automation.core.settings.service;

import com.automation.core.global.exception.ApiException;
import com.automation.core.settings.dto.request.UpdateBrandingRequest;
import com.automation.core.settings.dto.response.BrandingResponse;
import com.automation.core.settings.enums.BrandingAssetKind;
import com.automation.core.settings.model.BrandingAsset;
import com.automation.core.settings.model.BrandingAssetVersion;
import com.automation.core.settings.model.SystemSetting;
import com.automation.core.settings.repository.BrandingAssetRepository;
import com.automation.core.settings.repository.SystemSettingRepository;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Stream;

/** Application name, tagline, logo and favicon shown by the portal, including before anyone signs in. */
@Slf4j
@Service
@RequiredArgsConstructor
public class BrandingService {

    static final String APP_NAME = "branding.app_name";
    static final String TAGLINE = "branding.tagline";

    public static final long MAX_LOGO_BYTES = 1024 * 1024;
    public static final long MAX_FAVICON_BYTES = 256 * 1024;

    public static final String LOGO_TOO_LARGE = "The logo must be 1 MB or smaller.";
    public static final String FAVICON_TOO_LARGE = "The favicon must be 256 KB or smaller.";
    static final String LOGO_WRONG_TYPE = "Choose a PNG, JPG or WebP image.";
    static final String FAVICON_WRONG_TYPE = "Choose a PNG or ICO image.";

    private final SystemSettingRepository settings;
    private final BrandingAssetRepository assets;
    private final SettingsEditor editor;

    @Transactional(readOnly = true)
    public BrandingResponse get() {
        Map<String, SystemSetting> saved = new HashMap<>();
        settings.findAllById(List.of(APP_NAME, TAGLINE)).forEach(s -> saved.put(s.getSettingKey(), s));
        Map<BrandingAssetKind, BrandingAssetVersion> images = new EnumMap<>(BrandingAssetKind.class);
        assets.findVersions().forEach(v -> images.put(v.kind(), v));

        LocalDateTime updatedAt = Stream.concat(
                        saved.values().stream().map(SystemSetting::getUpdatedAt),
                        images.values().stream().map(BrandingAssetVersion::updatedAt))
                .filter(Objects::nonNull).max(Comparator.naturalOrder())
                .map(t -> t.truncatedTo(ChronoUnit.SECONDS)).orElse(null);

        return new BrandingResponse(
                valueOf(saved.get(APP_NAME)),
                valueOf(saved.get(TAGLINE)),
                imageUrl(images.get(BrandingAssetKind.LOGO)),
                imageUrl(images.get(BrandingAssetKind.FAVICON)),
                updatedAt);
    }

    @Transactional
    public BrandingResponse update(UpdateBrandingRequest request) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        String appName = request == null || request.appName() == null ? "" : request.appName().trim();
        if (appName.length() < 2 || appName.length() > 60) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter the application name");
        }
        String tagline = request.tagline() == null || request.tagline().isBlank() ? null : request.tagline().trim();
        if (tagline != null && tagline.length() > 80) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The tagline must be 80 characters or fewer.");
        }

        List<String> changed = new ArrayList<>();
        save(APP_NAME, appName, "application name", changed);
        save(TAGLINE, tagline, "tagline", changed);
        if (!changed.isEmpty()) {
            log.info("Branding changed by {}: {}", editor.email(), String.join(", ", changed));
        }
        return get();
    }

    @Transactional
    public BrandingResponse upload(BrandingAssetKind kind, MultipartFile file) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        boolean logo = kind == BrandingAssetKind.LOGO;
        if (file != null && file.getSize() > (logo ? MAX_LOGO_BYTES : MAX_FAVICON_BYTES)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, logo ? LOGO_TOO_LARGE : FAVICON_TOO_LARGE);
        }
        byte[] bytes = read(file);
        Set<ImageType> allowed = logo ? EnumSet.of(ImageType.PNG, ImageType.JPEG, ImageType.WEBP) : EnumSet.of(ImageType.PNG, ImageType.ICO);
        ImageType type = ImageType.detect(bytes).filter(allowed::contains)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, logo ? LOGO_WRONG_TYPE : FAVICON_WRONG_TYPE));

        // Time-based so a version is never reused, even after the image is deleted and uploaded again: browsers
        // keep an image URL for a year
        long version = Math.max(System.currentTimeMillis(), assets.findById(kind).map(a -> a.getVersion() + 1).orElse(0L));
        assets.save(new BrandingAsset(kind, type.contentType(), bytes, version, LocalDateTime.now(), editor.displayName()));
        log.info("Branding {} uploaded by {} ({}, {} bytes)", label(kind), editor.email(), type.contentType(), bytes.length);
        return get();
    }

    @Transactional
    public BrandingResponse delete(BrandingAssetKind kind) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        if (assets.existsById(kind)) {
            assets.deleteById(kind);
            log.info("Branding {} removed by {}", label(kind), editor.email());
        }
        return get();
    }

    @Transactional(readOnly = true)
    public Optional<BrandingAsset> image(BrandingAssetKind kind) {
        return assets.findById(kind);
    }

    private void save(String key, String value, String label, List<String> changed) {
        Optional<SystemSetting> existing = settings.findById(key);
        String old = existing.map(SystemSetting::getSettingValue).orElse(null);
        if (existing.isPresent() && Objects.equals(old, value)) {
            return;
        }
        settings.save(new SystemSetting(key, value, LocalDateTime.now(), editor.displayName()));
        changed.add(label);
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

    private static String valueOf(SystemSetting setting) {
        return setting == null ? null : setting.getSettingValue();
    }

    private static String imageUrl(BrandingAssetVersion image) {
        return image == null ? null : "/api/settings/branding/" + label(image.kind()) + "?v=" + image.version();
    }

    private static String label(BrandingAssetKind kind) {
        return kind.name().toLowerCase(Locale.ROOT);
    }
}
