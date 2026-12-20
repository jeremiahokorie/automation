package com.automation.core.settings.dto.response;

import com.automation.core.settings.enums.SettingsSource;

import java.time.LocalDateTime;
import java.util.List;

/** The payment settings in force. Never carries the secret key: only whether one is set and a hint. */
public record PaymentSettingsResponse(String provider, String baseUrl, String callbackUrl,
                                      List<String> allowedCallbackOrigins, String publicKey, boolean secretKeySet,
                                      String secretKeyHint, String mode, SettingsSource source,
                                      LocalDateTime updatedAt, String updatedBy) {
}
