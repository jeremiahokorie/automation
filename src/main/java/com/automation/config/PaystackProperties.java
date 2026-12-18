package com.automation.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "paystack")
@Component
@Data
public class PaystackProperties {
    private String baseUrl = "https://api.paystack.co";
    private String secretKey;
    /** Portal page Paystack returns the applicant to, with ?reference= appended. */
    private String callbackUrl;
    /**
     * Sites (scheme://host[:port]) the portal may name as its own callback page when starting a payment.
     * The site of {@link #callbackUrl} is always allowed.
     */
    private List<String> allowedCallbackOrigins = new ArrayList<>();
    /** Re-checks unfinished payments with Paystack in the background, for when the webhook and callback page are missed. */
    private Reconcile reconcile = new Reconcile();

    @Data
    public static class Reconcile {
        private boolean enabled = true;
        /** Only payments started within this many hours are re-checked. */
        private int lookbackHours = 48;
    }
}
