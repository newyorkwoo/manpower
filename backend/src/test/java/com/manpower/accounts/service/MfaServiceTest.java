package com.manpower.accounts.service;

import static org.assertj.core.api.Assertions.assertThat;

import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.code.HashingAlgorithm;
import dev.samstevens.totp.time.SystemTimeProvider;
import org.junit.jupiter.api.Test;

class MfaServiceTest {

    private final MfaService mfaService = new MfaService();

    @Test
    void verifyAcceptsACorrectlyGeneratedCode() throws Exception {
        String secret = mfaService.generateSecret();
        String code = new DefaultCodeGenerator(HashingAlgorithm.SHA1)
                .generate(secret, new SystemTimeProvider().getTime() / 30);

        assertThat(mfaService.verify(secret, code)).isTrue();
    }

    @Test
    void verifyRejectsAWrongCode() {
        String secret = mfaService.generateSecret();

        assertThat(mfaService.verify(secret, "000000")).isFalse();
    }

    @Test
    void verifyRejectsBlankCode() {
        String secret = mfaService.generateSecret();

        assertThat(mfaService.verify(secret, "")).isFalse();
        assertThat(mfaService.verify(secret, null)).isFalse();
    }

    @Test
    void qrCodeDataUriProducesAPngDataUri() {
        String secret = mfaService.generateSecret();

        String dataUri = mfaService.qrCodeDataUri("E00001", secret);

        assertThat(dataUri).startsWith("data:image/png;base64,");
    }
}
