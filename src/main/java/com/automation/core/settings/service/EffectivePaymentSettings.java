package com.automation.core.settings.service;

import com.automation.config.PaystackProperties;
import com.automation.core.settings.enums.SettingsSource;

import java.time.LocalDateTime;
import java.util.List;

/**
 * The Paystack settings in force: each value saved in the portal, otherwise the matching {@link PaystackProperties}
 * value. {@link #toString()} never prints the keys.
 *
 * @param previousSecretKey     the key in use before the last change, accepted until {@code previousKeyValidUntil}
 *                              so payments started just before the change can still be confirmed
 */
public record EffectivePaymentSettings(String baseUrl, String callbackUrl, List<String> allowedCallbackOrigins,
                                       String publicKey, String secretKey, String previousSecretKey,
                                       LocalDateTime previousKeyValidUntil, SettingsSource source,
                                       LocalDateTime updatedAt, String updatedBy) {

    public EffectivePaymentSettings {
        allowedCallbackOrigins = allowedCallbackOrigins == null ? List.of() : List.copyOf(allowedCallbackOrigins);
    }

    /** The settings from application.properties and the environment alone. */
    public static EffectivePaymentSettings fromProperties(PaystackProperties properties) {
        return new EffectivePaymentSettings(properties.getBaseUrl(), properties.getCallbackUrl(),
                properties.getAllowedCallbackOrigins(), null, blankToNull(properties.getSecretKey()), null, null,
                SettingsSource.DEFAULT, null, null);
    }

    public boolean hasSecretKey() {
        return secretKey != null && !secretKey.isBlank();
    }

    /** The previous secret key while its grace period lasts, otherwise null. */
    public String activePreviousSecretKey() {
        return previousSecretKey != null && previousKeyValidUntil != null && LocalDateTime.now().isBefore(previousKeyValidUntil)
                ? previousSecretKey : null;
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    @Override
    public String toString() {
        return "EffectivePaymentSettings[baseUrl=" + baseUrl + ", callbackUrl=" + callbackUrl
                + ", allowedCallbackOrigins=" + allowedCallbackOrigins + ", publicKey=" + publicKey
                + ", secretKeySet=" + hasSecretKey() + ", previousKeyValidUntil=" + previousKeyValidUntil
                + ", source=" + source + ", updatedAt=" + updatedAt + ", updatedBy=" + updatedBy + "]";
    }
}
