package com.automation.core.settings.dto.request;

import java.util.List;

/**
 * Body of PUT /api/settings/payment and POST /api/settings/payment/test. A missing secretKey keeps (or tests)
 * the saved one.
 */
public record UpdatePaymentSettingsRequest(String baseUrl, String callbackUrl, List<String> allowedCallbackOrigins,
                                           String publicKey, String secretKey) {

    /** Never prints the secret key. */
    @Override
    public String toString() {
        return "UpdatePaymentSettingsRequest[baseUrl=" + baseUrl + ", callbackUrl=" + callbackUrl
                + ", allowedCallbackOrigins=" + allowedCallbackOrigins + ", publicKey=" + publicKey
                + ", secretKey=" + (secretKey == null ? "null" : "(hidden)") + "]";
    }
}
