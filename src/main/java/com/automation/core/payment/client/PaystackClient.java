package com.automation.core.payment.client;

import com.automation.core.global.exception.ApiException;
import com.automation.core.settings.service.EffectivePaymentSettings;
import com.automation.core.settings.service.PaymentSettingsService;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.BufferingClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Calls Paystack with the settings in force ({@link PaymentSettingsService#effective()}), read on every request so
 * a change saved in the portal applies at once.
 */
@Slf4j
@Component
public class PaystackClient {

    private final PaymentSettingsService settings;
    private final RestClient http;

    @Autowired
    public PaystackClient(PaymentSettingsService settings) {
        this(settings, defaultClient());
    }

    /** For tests: a client bound to a mock server. */
    public PaystackClient(PaymentSettingsService settings, RestClient http) {
        this.settings = settings;
        this.http = http;
    }

    private static RestClient defaultClient() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(20));
        // Buffered so requests carry a Content-Length instead of being chunked
        return RestClient.builder().requestFactory(new BufferingClientHttpRequestFactory(factory)).build();
    }

    /** Starts a transaction and returns the checkout URL to redirect the applicant to. */
    public String initialize(String email, long amountKobo, String currency, String reference, String trackingReference,
                             String callbackUrl) {
        EffectivePaymentSettings s = settings.effective();
        String key = secretKey(s);
        Map<String, Object> body = Map.of(
                "email", email,
                "amount", amountKobo,
                "currency", currency,
                "reference", reference,
                "callback_url", callbackUrl,
                "metadata", Map.of("trackingReference", trackingReference));

        JsonNode data = call(() -> http.post().uri(uri(s.baseUrl(), "/transaction/initialize"))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + key)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve().body(JsonNode.class));
        return data.path("authorization_url").asText();
    }

    public boolean isConfigured() {
        return settings.effective().hasSecretKey();
    }

    /**
     * Asks Paystack for a transaction's result. After a key change, a payment started with the previous key is
     * only known to that key's account, so the previous key is tried while its grace period lasts.
     */
    public PaystackTransaction verify(String reference) {
        EffectivePaymentSettings s = settings.effective();
        String key = secretKey(s);
        try {
            return verifyWith(s.baseUrl(), key, reference);
        } catch (ReferenceNotFoundException notFound) {
            String previous = s.activePreviousSecretKey();
            if (previous != null && !previous.equals(key)) {
                try {
                    return verifyWith(s.baseUrl(), previous, reference);
                } catch (ReferenceNotFoundException alsoNotFound) {
                    // fall through
                }
            }
            log.error("Paystack does not know payment reference {}", reference);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The payment provider is unavailable. Please try again.");
        }
    }

    private PaystackTransaction verifyWith(String baseUrl, String key, String reference) {
        JsonNode data = call(() -> http.get().uri(uri(baseUrl, "/transaction/verify/{reference}", reference))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + key)
                .retrieve().body(JsonNode.class));
        return new PaystackTransaction(
                data.path("status").asText(),
                data.path("amount").asLong(),
                data.path("currency").asText(),
                data.path("channel").asText(null),
                data.path("gateway_response").asText(null));
    }

    /**
     * Paystack signs the raw request body with HMAC-SHA512 using the secret key. A signature made with the previous
     * key is accepted while its grace period lasts, for events about payments started before the change.
     */
    public boolean isValidSignature(byte[] body, String signature) {
        if (signature == null) {
            return false;
        }
        EffectivePaymentSettings s = settings.effective();
        if (signatureMatches(secretKey(s), body, signature)) {
            return true;
        }
        String previous = s.activePreviousSecretKey();
        return previous != null && signatureMatches(previous, body, signature);
    }

    /**
     * Checks a secret key against Paystack without changing anything.
     *
     * @throws ApiException 400 if Paystack rejects the key, 502 if Paystack cannot be reached or fails
     */
    public void checkKey(String baseUrl, String secretKey) {
        URI uri = UriComponentsBuilder.fromUriString(baseUrl).path("/transaction").queryParam("perPage", 1).build().toUri();
        try {
            http.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + secretKey).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.Unauthorized e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Paystack rejected this secret key");
        } catch (RestClientResponseException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY,
                    "Paystack at " + baseUrl + " answered with an error (HTTP " + e.getStatusCode().value() + ")");
        } catch (RestClientException e) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Could not reach Paystack at " + baseUrl);
        }
    }

    private static boolean signatureMatches(String key, byte[] body, String signature) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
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
                throw providerRejected();
            }
            return response.path("data");
        } catch (RestClientResponseException e) {
            if (isReferenceNotFound(e)) {
                throw new ReferenceNotFoundException();
            }
            log.error("Paystack request failed: {}", e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The payment provider is unavailable. Please try again.");
        } catch (RestClientException e) {
            log.error("Paystack request failed: {}", e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The payment provider is unavailable. Please try again.");
        }
    }

    /** Paystack answers 400 or 404 "Transaction reference not found" for a reference another account created. */
    private static boolean isReferenceNotFound(RestClientResponseException e) {
        int status = e.getStatusCode().value();
        return (status == 400 || status == 404)
                && e.getResponseBodyAsString().toLowerCase(Locale.ROOT).contains("reference not found");
    }

    private static ApiException providerRejected() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "The payment provider rejected the request. Please try again.");
    }

    private static URI uri(String baseUrl, String path, Object... variables) {
        return UriComponentsBuilder.fromUriString(baseUrl).path(path).buildAndExpand(variables).encode().toUri();
    }

    private static String secretKey(EffectivePaymentSettings s) {
        if (!s.hasSecretKey()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Online payment is not configured");
        }
        return s.secretKey();
    }

    private static class ReferenceNotFoundException extends RuntimeException {
        ReferenceNotFoundException() {
            super(null, null, false, false);
        }
    }
}
