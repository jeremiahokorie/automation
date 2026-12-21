package com.automation.core.settings.service;

import com.automation.core.payment.client.PaystackClient;
import com.automation.core.settings.dto.request.UpdatePaymentSettingsRequest;
import com.automation.core.settings.dto.response.PaymentConnectionTestResponse;
import com.automation.core.global.exception.ApiException;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Locale;

/** Checks Paystack settings against Paystack before they are saved. Saves nothing. */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentConnectionTestService {

    private final PaymentSettingsService settings;
    private final PaystackClient paystackClient;
    private final SettingsEditor editor;

    public PaymentConnectionTestResponse test(UpdatePaymentSettingsRequest request) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        PaymentSettingsService.ValidatedSettings valid = settings.validate(request);
        try {
            paystackClient.checkKey(valid.baseUrl(), valid.secretKey());
        } catch (ApiException e) {
            log.info("Paystack connection test by {} failed: {}", editor.email(), e.getMessage());
            throw e;
        }
        String mode = PaymentSettingsService.mode(valid.secretKey());
        log.info("Paystack connection test by {} succeeded ({} mode)", editor.email(), mode);
        return new PaymentConnectionTestResponse(true,
                "Connected to Paystack" + (mode == null ? "." : " in " + mode.toLowerCase(Locale.ROOT) + " mode."), mode);
    }
}
