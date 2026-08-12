package com.manpower.common.crypto;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.security.GeneralSecurityException;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * AES-256-GCM field-level encryption, applied explicitly via {@code @Convert} on PII
 * columns (national ID, MFA secret, leave/DSR free-text reason fields) -- never
 * autoApply, so a plain column is never accidentally encrypted.
 *
 * A fresh random IV is generated per call (see {@link AesGcmCodec}), so the same
 * plaintext never produces the same ciphertext twice -- which is exactly why
 * equality/uniqueness lookups can't run against this column directly and need the
 * separate {@link BlindIndexService} index instead.
 *
 * Upgrade over the Django project's hand-rolled Fernet (AES-CBC+HMAC) converter: GCM is
 * an AEAD mode, so authentication is built in rather than bolted on. Keyed by
 * {@code manpower.encryption.field-key}, deliberately a different secret than the
 * blind-index key (see BlindIndexService) so the two can be rotated independently.
 */
@Converter
@Component
public class EncryptedStringConverter implements AttributeConverter<String, String> {

    private final SecretKey key;

    public EncryptedStringConverter(@Value("${manpower.encryption.field-key}") String base64Key) {
        this.key = AesGcmCodec.keyFromBase64(base64Key);
    }

    @Override
    public String convertToDatabaseColumn(String attribute) {
        if (attribute == null) {
            return null;
        }
        try {
            return AesGcmCodec.encrypt(attribute, key);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to encrypt field", e);
        }
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        if (dbData == null) {
            return null;
        }
        try {
            return AesGcmCodec.decrypt(dbData, key);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Failed to decrypt field", e);
        }
    }
}
