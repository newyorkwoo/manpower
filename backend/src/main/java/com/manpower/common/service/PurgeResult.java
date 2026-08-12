package com.manpower.common.service;

import java.time.LocalDate;

public record PurgeResult(
        LocalDate punchCutoff,
        LocalDate auditCutoff,
        long eligiblePunchCount,
        long eligibleAuditCount,
        long deletedPunchCount,
        long deletedAuditCount,
        long protectedPunchCount) {
}
