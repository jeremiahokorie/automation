package com.automation.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@ConfigurationProperties(prefix = "paystack")
@Component
@Data
public class PaystackProperties {
    private String baseUrl = "https://api.paystack.co";
    private String secretKey;
    /** Portal page Paystack returns the applicant to, with ?reference= appended. */
    private String callbackUrl;
}
