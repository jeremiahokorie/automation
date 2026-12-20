package com.automation.core.settings.model;

import com.automation.core.settings.enums.BrandingAssetKind;

import java.time.LocalDateTime;

/** A branding image without its bytes. */
public record BrandingAssetVersion(BrandingAssetKind kind, long version, LocalDateTime updatedAt) {
}
