package com.manpower.common.crypto;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Deterministic HMAC-SHA256 index for columns encrypted with {@link EncryptedStringConverter}.
 * Encryption is non-deterministic (random IV per call), so equality/uniqueness lookups
 * (e.g. Employee.nationalIdIndex) run against this separate index column instead of the
 * encrypted column itself.
 *
 * Keyed by {@code manpower.encryption.blind-index-key}, deliberately different from the
 * field-encryption key: rotating this key requires recomputing every index value across
 * the whole table in one coordinated pass, while rotating the encryption key does not --
 * two different operational costs, two different rotation schedules.
 */
@Service
public class BlindIndexService {

    private final SecretKeySpec key;

    public BlindIndexService(@Value("${manpower.encryption.blind-index-key}") String base64Key) {
        this.key = new SecretKeySpec(Base64.getDecoder().decode(base64Key), "HmacSHA256");
    }

    public String compute(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            byte[] digest = mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (InvalidKeyException | NoSuchAlgorithmException e) {
            throw new IllegalStateException("Failed to compute blind index", e);
        }
    }
}
