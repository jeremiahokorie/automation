package com.automation.core.settings.service;

import com.automation.config.SettingsProperties;
import com.automation.core.global.exception.ApiException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM for secret settings, stored as base64(iv || ciphertext) with a random 12-byte IV per value. The
 * setting's key is bound in as associated data, so a stored value cannot be moved to another setting. The key
 * comes from SETTINGS_ENCRYPTION_KEY; without it, secrets cannot be saved and everything else keeps working.
 */
@Slf4j
@Component
public class SettingsEncryptor {

    public static final String NOT_CONFIGURED = "Settings encryption is not configured on the server";

    private static final int IV_BYTES = 12;
    private static final int TAG_BITS = 128;

    private final SecureRandom random = new SecureRandom();
    private final SecretKey key;

    public SettingsEncryptor(SettingsProperties properties) {
        this.key = parse(properties.getEncryptionKey());
    }

    public boolean isConfigured() {
        return key != null;
    }

    /** @throws ApiException 503 when SETTINGS_ENCRYPTION_KEY is not set */
    public String encrypt(String plain, String settingKey) {
        if (key == null) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, NOT_CONFIGURED);
        }
        try {
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(settingKey.getBytes(StandardCharsets.UTF_8));
            byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not encrypt setting " + settingKey, e);
        }
    }

    /** @throws IllegalStateException when the value cannot be decrypted, for example after the key was changed */
    public String decrypt(String stored, String settingKey) {
        if (key == null) {
            throw new IllegalStateException(NOT_CONFIGURED);
        }
        try {
            byte[] all = Base64.getDecoder().decode(stored);
            if (all.length <= IV_BYTES) {
                throw new IllegalStateException("Setting " + settingKey + " is not a valid encrypted value");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, all, 0, IV_BYTES));
            cipher.updateAAD(settingKey.getBytes(StandardCharsets.UTF_8));
            return new String(cipher.doFinal(all, IV_BYTES, all.length - IV_BYTES), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Could not decrypt setting " + settingKey, e);
        }
    }

    private static SecretKey parse(String base64) {
        if (base64 == null || base64.isBlank()) {
            log.warn("SETTINGS_ENCRYPTION_KEY is not set: Paystack keys cannot be saved in the portal");
            return null;
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(base64.trim());
            if (bytes.length == 32) {
                return new SecretKeySpec(bytes, "AES");
            }
        } catch (IllegalArgumentException ignored) {
            // reported below, without the value
        }
        log.error("SETTINGS_ENCRYPTION_KEY must be the base64 of 32 bytes (openssl rand -base64 32): Paystack keys cannot be saved in the portal");
        return null;
    }
}
