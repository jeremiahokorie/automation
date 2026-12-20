package com.automation.config;

import lombok.Data;
import lombok.ToString;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "settings")
@Component
@Data
public class SettingsProperties {

    /** Base64 of 32 bytes, from SETTINGS_ENCRYPTION_KEY. Encrypts the Paystack secret key saved in the portal. */
    @ToString.Exclude
    private String encryptionKey;

    private Payment payment = new Payment();

    @Data
    public static class Payment {
        /** Hosts the Paystack API address may point at, so the secret key is never sent anywhere else. */
        private List<String> allowedApiHosts = new ArrayList<>(List.of("api.paystack.co"));
    }
}
