package com.automation.core.settings.dto.response;

import java.time.LocalDateTime;

/** Null fields mean "not set": the portal then uses its built-in default. Image URLs are API paths with a version. */
public record BrandingResponse(String appName, String tagline, String logoUrl, String faviconUrl, LocalDateTime updatedAt) {
}
