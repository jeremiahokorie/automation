package com.automation.core.payment.client;

import com.automation.config.PaystackProperties;
import com.automation.core.global.exception.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.function.Supplier;

@Slf4j
@Component
public class PaystackClient {

    private final PaystackProperties properties;
    private final RestClient http;

    public PaystackClient(PaystackProperties properties) {
        this.properties = properties;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(20));
        this.http = RestClient.builder().baseUrl(properties.getBaseUrl())
                // Buffered so requests carry a Content-Length instead of being chunked
                .requestFactory(new BufferingClientHttpRequestFactory(factory)).build();
    }

    /** Starts a transaction and returns the checkout URL to redirect the applicant to. */
    public String initialize(String email, long amountKobo, String currency, String reference, String trackingReference,
                             String callbackUrl) {
        Map<String, Object> body = Map.of(
                "email", email,
                "amount", amountKobo,
                "currency", currency,
                "reference", reference,
                "callback_url", callbackUrl,
                "metadata", Map.of("trackingReference", trackingReference));

        JsonNode data = call(() -> http.post().uri("/transaction/initialize")
                .header("Authorization", bearer())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve().body(JsonNode.class));
        return data.path("authorization_url").asText();
    }

    public boolean isConfigured() {
        return properties.getSecretKey() != null && !properties.getSecretKey().isBlank();
    }

    public PaystackTransaction verify(String reference) {
        JsonNode data = call(() -> http.get().uri("/transaction/verify/{reference}", reference)
                .header("Authorization", bearer())
                .retrieve().body(JsonNode.class));
        return new PaystackTransaction(
                data.path("status").asText(),
                data.path("amount").asLong(),
                data.path("currency").asText(),
                data.path("channel").asText(null),
                data.path("gateway_response").asText(null));
    }

    /** Paystack signs the raw request body with HMAC-SHA512 using the secret key. */
    public boolean isValidSignature(byte[] body, String signature) {
        if (signature == null) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(secretKey().getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            String expected = HexFormat.of().formatHex(mac.doFinal(body));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA512 unavailable", e);
        }
    }

    private JsonNode call(Supplier<JsonNode> request) {
        try {
            JsonNode response = request.get();
            if (response == null || !response.path("status").asBoolean()) {
                log.error("Paystack rejected the request: {}", response == null ? "empty response" : response.path("message").asText());
                throw new ApiException(HttpStatus.BAD_GATEWAY, "The payment provider rejected the request. Please try again.");
            }
            return response.path("data");
        } catch (RestClientException e) {
            log.error("Paystack request failed: {}", e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The payment provider is unavailable. Please try again.");
        }
    }

    private String bearer() {
        return "Bearer " + secretKey();
    }

    private String secretKey() {
        String key = properties.getSecretKey();
        if (key == null || key.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Online payment is not configured");
        }
        return key;
    }
}
