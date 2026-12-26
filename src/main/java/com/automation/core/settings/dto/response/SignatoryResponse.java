package com.automation.core.settings.dto.response;

import com.automation.core.settings.enums.SignatoryKey;

import java.time.LocalDateTime;
import java.util.List;

/**
 * One authority that signs permits.
 *
 * @param signatureUrl {@code /api/settings/signatories/{key}/signature?v=n}, global admins only; null when none
 * @param updatedBy    email of the global admin who last changed it
 */
public record SignatoryResponse(SignatoryKey key, String ministry, String title, String name, String signatureUrl,
                                List<String> documents, LocalDateTime updatedAt, String updatedBy) {
}
