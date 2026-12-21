package com.automation.core.settings.service;

import com.automation.config.PaystackProperties;
import com.automation.config.SettingsProperties;
import com.automation.core.global.exception.ApiException;
import com.automation.core.payment.service.PaymentService;
import com.automation.core.settings.dto.request.UpdatePaymentSettingsRequest;
import com.automation.core.settings.dto.response.PaymentSettingsResponse;
import com.automation.core.settings.enums.SettingsSource;
import com.automation.core.settings.model.SystemSetting;
import com.automation.core.settings.repository.SystemSettingRepository;
import com.automation.util.SecurityUtils;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Paystack settings a super admin can change in the portal. {@link #effective()} is what payments use: the saved
 * values, falling back to {@link PaystackProperties}. The secret key is stored encrypted and never returned.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentSettingsService {

    static final String BASE_URL = "payment.base_url";
    static final String CALLBACK_URL = "payment.callback_url";
    static final String ALLOWED_CALLBACK_ORIGINS = "payment.allowed_callback_origins";
    static final String PUBLIC_KEY = "payment.public_key";
    static final String SECRET_KEY = "payment.secret_key";
    static final String PREVIOUS_SECRET_KEY = "payment.previous_secret_key";
    static final String SECRET_KEY_CHANGED_AT = "payment.secret_key_changed_at";
    private static final String PREFIX = "payment.";

    static final String MISSING_SECRET_KEY = "Enter the Paystack secret key";
    static final String BAD_SECRET_KEY = "A Paystack secret key starts with sk_live_ or sk_test_";
    static final String BAD_PUBLIC_KEY = "A Paystack public key starts with pk_live_ or pk_test_";
    static final String MIXED_MODES = "Use a public key and secret key from the same mode (both live or both test).";
    static final String BAD_BASE_URL = "Use the Paystack API address, https://api.paystack.co";
    static final String BAD_CALLBACK_URL = "Enter the callback page as a full address starting with https:// or http://";
    static final String BAD_ORIGIN = "Each allowed callback site must be scheme://host[:port], for example https://eprocess.space";

    private static final Pattern SECRET_KEY_FORMAT = Pattern.compile("^sk_(live|test)_\\w+$");
    private static final Pattern PUBLIC_KEY_FORMAT = Pattern.compile("^pk_(live|test)_\\w+$");
    /** Saving clears the cache at once; the expiry only lets other server instances pick up a change. */
    private static final Duration CACHE_TTL = Duration.ofSeconds(60);

    private final SystemSettingRepository repository;
    private final PaystackProperties properties;
    private final SettingsProperties settingsProperties;
    private final SettingsEncryptor encryptor;
    private final SettingsEditor editor;
    private final ObjectMapper objectMapper;

    private volatile Cached cache;

    private record Cached(EffectivePaymentSettings settings, long loadedAtNanos) {
    }

    /** Settings checked and tidied by {@link #validate}, with the secret key to use (sent or already in force). */
    record ValidatedSettings(String baseUrl, String callbackUrl, List<String> allowedCallbackOrigins,
                             String publicKey, String secretKey, boolean secretKeySent) {
        @Override
        public String toString() {
            return "ValidatedSettings[baseUrl=" + baseUrl + "]";
        }
    }

    /** The settings in force. Cached in memory; a save clears the cache. */
    public EffectivePaymentSettings effective() {
        Cached current = cache;
        if (current != null && System.nanoTime() - current.loadedAtNanos() < CACHE_TTL.toNanos()) {
            return current.settings();
        }
        EffectivePaymentSettings loaded = load();
        cache = new Cached(loaded, System.nanoTime());
        return loaded;
    }

    public void clearCache() {
        cache = null;
    }

    public PaymentSettingsResponse get() {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        return toResponse(load());
    }

    @Transactional
    public PaymentSettingsResponse update(UpdatePaymentSettingsRequest request) {
        SecurityUtils.requireGlobalAdmin(SecurityUtils.SETTINGS_DENIED);
        EffectivePaymentSettings current = load();
        ValidatedSettings valid = validate(request, current);
        boolean secretChanged = valid.secretKeySent() && !valid.secretKey().equals(current.secretKey());
        if (secretChanged && !encryptor.isConfigured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, SettingsEncryptor.NOT_CONFIGURED);
        }

        LocalDateTime now = LocalDateTime.now();
        String by = editor.displayName();
        List<SystemSetting> rows = new ArrayList<>();
        rows.add(new SystemSetting(BASE_URL, valid.baseUrl(), now, by));
        rows.add(new SystemSetting(CALLBACK_URL, valid.callbackUrl(), now, by));
        rows.add(new SystemSetting(ALLOWED_CALLBACK_ORIGINS, toJson(valid.allowedCallbackOrigins()), now, by));
        rows.add(new SystemSetting(PUBLIC_KEY, valid.publicKey(), now, by));

        List<String> changed = new ArrayList<>();
        if (!valid.baseUrl().equals(current.baseUrl())) changed.add("API URL");
        if (!valid.callbackUrl().equals(current.callbackUrl())) changed.add("callback URL");
        if (!valid.allowedCallbackOrigins().equals(current.allowedCallbackOrigins())) changed.add("allowed callback sites");
        if (!Objects.equals(valid.publicKey(), current.publicKey())) changed.add("public key");

        if (secretChanged) {
            changed.add("secret key");
            rows.add(new SystemSetting(SECRET_KEY, encryptor.encrypt(valid.secretKey(), SECRET_KEY), now, by));
            if (current.hasSecretKey()) {
                // Payments started with the old key can still be confirmed for the reconcile window
                rows.add(new SystemSetting(PREVIOUS_SECRET_KEY, encryptor.encrypt(current.secretKey(), PREVIOUS_SECRET_KEY), now, by));
                rows.add(new SystemSetting(SECRET_KEY_CHANGED_AT, now.toString(), now, by));
            } else {
                repository.deleteAllById(List.of(PREVIOUS_SECRET_KEY, SECRET_KEY_CHANGED_AT));
            }
        }
        repository.saveAll(rows);
        clearCacheNowAndAfterCommit();

        log.info("Payment settings changed by {}: {}", editor.email(), changed.isEmpty() ? "no changes" : String.join(", ", changed));
        return toResponse(load());
    }

    /**
     * Checks a request as PUT does. A missing secret key means the key in force. Used by the save and by the
     * connection test.
     */
    ValidatedSettings validate(UpdatePaymentSettingsRequest request) {
        return validate(request, effective());
    }

    ValidatedSettings validate(UpdatePaymentSettingsRequest request, EffectivePaymentSettings current) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, BAD_BASE_URL);
        }
        String sentSecret = EffectivePaymentSettings.blankToNull(request.secretKey());
        if (sentSecret != null && !SECRET_KEY_FORMAT.matcher(sentSecret).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, BAD_SECRET_KEY);
        }
        String publicKey = EffectivePaymentSettings.blankToNull(request.publicKey());
        if (publicKey != null && !PUBLIC_KEY_FORMAT.matcher(publicKey).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, BAD_PUBLIC_KEY);
        }
        String secretKey = sentSecret != null ? sentSecret : current.secretKey();
        if (secretKey == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, MISSING_SECRET_KEY);
        }
        if (publicKey != null && !Objects.equals(mode(publicKey), mode(secretKey))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, MIXED_MODES);
        }
        String baseUrl = validateBaseUrl(request.baseUrl());

        String callbackUrl = EffectivePaymentSettings.blankToNull(request.callbackUrl());
        if (PaymentService.originOf(callbackUrl) == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, BAD_CALLBACK_URL);
        }

        LinkedHashSet<String> origins = new LinkedHashSet<>();
        for (String value : Optional.ofNullable(request.allowedCallbackOrigins()).orElse(List.of())) {
            String trimmed = value == null ? "" : value.trim();
            String origin = PaymentService.originOf(trimmed);
            if (origin == null || !origin.equals(trimmed.toLowerCase(Locale.ROOT))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, BAD_ORIGIN);
            }
            origins.add(origin);
        }
        return new ValidatedSettings(baseUrl, callbackUrl, List.copyOf(origins), publicKey, secretKey, sentSecret != null);
    }

    /** Only https and an allowed host, so the secret key is never sent to another server. */
    String validateBaseUrl(String value) {
        String trimmed = EffectivePaymentSettings.blankToNull(value);
        if (trimmed == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, BAD_BASE_URL);
        }
        try {
            URI uri = new URI(trimmed);
            Set<String> allowedHosts = new HashSet<>();
            settingsProperties.getPayment().getAllowedApiHosts().forEach(h -> allowedHosts.add(h.trim().toLowerCase(Locale.ROOT)));
            boolean ok = "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && allowedHosts.contains(uri.getHost().toLowerCase(Locale.ROOT))
                    && uri.getRawUserInfo() == null && uri.getRawQuery() == null && uri.getRawFragment() == null
                    && (uri.getPort() == -1 || uri.getPort() == 443);
            if (!ok) {
                throw new ApiException(HttpStatus.BAD_REQUEST, BAD_BASE_URL);
            }
        } catch (URISyntaxException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, BAD_BASE_URL);
        }
        return trimmed.replaceAll("/+$", "");
    }

    /** "LIVE" for an sk_live_/pk_live_ key, "TEST" for a test key, otherwise null. */
    public static String mode(String key) {
        if (key == null) return null;
        if (key.startsWith("sk_live_") || key.startsWith("pk_live_")) return "LIVE";
        if (key.startsWith("sk_test_") || key.startsWith("pk_test_")) return "TEST";
        return null;
    }

    /** The sk_live_ or sk_test_ prefix, ••••, then the last 4 characters. */
    static String hint(String secretKey) {
        if (secretKey == null) return null;
        String prefix = secretKey.startsWith("sk_live_") ? "sk_live_" : secretKey.startsWith("sk_test_") ? "sk_test_" : "";
        String rest = secretKey.substring(prefix.length());
        // Short (test) values would give most of the key away
        return prefix + "••••" + (rest.length() >= 8 ? rest.substring(rest.length() - 4) : "");
    }

    PaymentSettingsResponse toResponse(EffectivePaymentSettings s) {
        return new PaymentSettingsResponse("PAYSTACK", s.baseUrl(), s.callbackUrl(), s.allowedCallbackOrigins(),
                s.publicKey(), s.hasSecretKey(), hint(s.secretKey()), mode(s.secretKey()), s.source(),
                s.updatedAt() == null ? null : s.updatedAt().truncatedTo(ChronoUnit.SECONDS), s.updatedBy());
    }

    private EffectivePaymentSettings load() {
        Map<String, SystemSetting> saved = new HashMap<>();
        repository.findBySettingKeyStartingWith(PREFIX).forEach(s -> saved.put(s.getSettingKey(), s));
        if (saved.isEmpty()) {
            return EffectivePaymentSettings.fromProperties(properties);
        }

        EffectivePaymentSettings defaults = EffectivePaymentSettings.fromProperties(properties);
        String secretKey = saved.containsKey(SECRET_KEY) ? decrypt(saved.get(SECRET_KEY)) : defaults.secretKey();

        String previousKey = null;
        LocalDateTime validUntil = null;
        if (saved.containsKey(PREVIOUS_SECRET_KEY) && saved.containsKey(SECRET_KEY_CHANGED_AT)) {
            validUntil = parseTime(saved.get(SECRET_KEY_CHANGED_AT).getSettingValue())
                    .map(t -> t.plusHours(properties.getReconcile().getLookbackHours())).orElse(null);
            if (validUntil != null && LocalDateTime.now().isBefore(validUntil)) {
                previousKey = decrypt(saved.get(PREVIOUS_SECRET_KEY));
            } else {
                // The grace period is over: payments started with the old key are no longer re-checked
                repository.deleteAllById(List.of(PREVIOUS_SECRET_KEY, SECRET_KEY_CHANGED_AT));
                validUntil = null;
            }
        }

        SystemSetting latest = saved.values().stream()
                .filter(s -> s.getUpdatedAt() != null)
                .max(Comparator.comparing(SystemSetting::getUpdatedAt)).orElse(null);

        return new EffectivePaymentSettings(
                value(saved, BASE_URL).orElse(defaults.baseUrl()),
                value(saved, CALLBACK_URL).orElse(defaults.callbackUrl()),
                value(saved, ALLOWED_CALLBACK_ORIGINS).map(this::fromJson).orElse(defaults.allowedCallbackOrigins()),
                value(saved, PUBLIC_KEY).orElse(null),
                secretKey, previousKey, validUntil, SettingsSource.PORTAL,
                latest == null ? null : latest.getUpdatedAt(),
                latest == null ? null : latest.getUpdatedBy());
    }

    /** A saved key that cannot be decrypted (key missing or changed) is not used: payments refuse rather than guess. */
    private String decrypt(SystemSetting setting) {
        if (setting.getSettingValue() == null) {
            return null;
        }
        try {
            return encryptor.decrypt(setting.getSettingValue(), setting.getSettingKey());
        } catch (IllegalStateException e) {
            log.error("Could not decrypt {}: check SETTINGS_ENCRYPTION_KEY, or save the Paystack secret key again", setting.getSettingKey());
            return null;
        }
    }

    private static Optional<String> value(Map<String, SystemSetting> saved, String key) {
        return Optional.ofNullable(saved.get(key)).map(SystemSetting::getSettingValue);
    }

    private static Optional<LocalDateTime> parseTime(String value) {
        try {
            return Optional.ofNullable(value).map(LocalDateTime::parse);
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    private String toJson(List<String> values) {
        try {
            return objectMapper.writeValueAsString(values);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private List<String> fromJson(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() { });
        } catch (JsonProcessingException e) {
            log.error("Saved {} is not a JSON list; using the configured sites", ALLOWED_CALLBACK_ORIGINS);
            return properties.getAllowedCallbackOrigins();
        }
    }

    private void clearCacheNowAndAfterCommit() {
        clearCache();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    clearCache();
                }
            });
        }
    }
}
