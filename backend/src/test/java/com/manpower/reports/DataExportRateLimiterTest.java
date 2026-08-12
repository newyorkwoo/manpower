package com.manpower.reports;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.manpower.AbstractIntegrationTest;
import com.manpower.reports.service.DataExportRateLimitExceededException;
import com.manpower.reports.service.DataExportRateLimiter;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class DataExportRateLimiterTest extends AbstractIntegrationTest {

    @Autowired
    private DataExportRateLimiter dataExportRateLimiter;

    @Test
    void the21stExportWithinAnHourIsRejected() {
        UUID actorId = UUID.randomUUID();

        assertThatCode(() -> {
            for (int i = 0; i < 20; i++) {
                dataExportRateLimiter.checkAndRecord(actorId);
            }
        }).doesNotThrowAnyException();

        assertThatThrownBy(() -> dataExportRateLimiter.checkAndRecord(actorId))
                .isInstanceOf(DataExportRateLimitExceededException.class);
    }

    @Test
    void differentActorsHaveIndependentLimits() {
        UUID actorA = UUID.randomUUID();
        UUID actorB = UUID.randomUUID();

        for (int i = 0; i < 20; i++) {
            dataExportRateLimiter.checkAndRecord(actorA);
        }

        assertThatCode(() -> dataExportRateLimiter.checkAndRecord(actorB)).doesNotThrowAnyException();
    }
}
