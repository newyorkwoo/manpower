package com.manpower.common.service;

import com.manpower.attendance.repository.PunchRecordRepository;
import com.manpower.common.audit.AuditLogRepository;
import java.time.OffsetDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Shared by the nightly scheduled job and a manual CLI trigger, so both use the same
 * "compute the cutoff, delete what's past it" logic rather than duplicating it. Punch
 * records have at least a 5-year statutory retention floor (Labor Standards Act §30).
 */
@Service
public class RetentionPurgeService {

    private final PunchRecordRepository punchRecordRepository;
    private final AuditLogRepository auditLogRepository;
    private final PunchRecordPurgeStep punchRecordPurgeStep;
    private final int retentionPunchRecordYears;
    private final int retentionAuditLogYears;

    public RetentionPurgeService(
            PunchRecordRepository punchRecordRepository,
            AuditLogRepository auditLogRepository,
            PunchRecordPurgeStep punchRecordPurgeStep,
            @Value("${manpower.retention.punch-record-years}") int retentionPunchRecordYears,
            @Value("${manpower.retention.audit-log-years}") int retentionAuditLogYears) {
        this.punchRecordRepository = punchRecordRepository;
        this.auditLogRepository = auditLogRepository;
        this.punchRecordPurgeStep = punchRecordPurgeStep;
        this.retentionPunchRecordYears = retentionPunchRecordYears;
        this.retentionAuditLogYears = retentionAuditLogYears;
    }

    public PurgeResult purgeExpiredRecords(boolean confirm) {
        OffsetDateTime now = OffsetDateTime.now();
        OffsetDateTime punchCutoff = now.minusYears(retentionPunchRecordYears);
        OffsetDateTime auditCutoff = now.minusYears(retentionAuditLogYears);

        long eligiblePunch = punchRecordRepository.countByTimestampBefore(punchCutoff);
        long eligibleAudit = auditLogRepository.countByTimestampBefore(auditCutoff);

        if (!confirm) {
            return new PurgeResult(punchCutoff.toLocalDate(), auditCutoff.toLocalDate(), eligiblePunch, eligibleAudit, 0, 0, 0);
        }

        long deletedPunch;
        long protectedPunch = 0;
        try {
            // Its own transaction (see PunchRecordPurgeStep's javadoc): by the time a
            // failure here propagates to this catch block, Spring has already rolled
            // back and closed that transaction cleanly, so this catch isn't fighting a
            // poisoned connection the way catching inside the same transaction would.
            deletedPunch = punchRecordPurgeStep.attemptDelete(punchCutoff);
        } catch (DataIntegrityViolationException e) {
            // One bulk DELETE statement: if any eligible row is still referenced by a
            // PunchCorrectionRequest, the whole statement fails and zero rows are
            // removed. There's no cheap way to know exactly how many of the eligible
            // rows were the actual blockers without a row-by-row pass, so this reports
            // the full eligible count as potentially protected (a conservative
            // overstatement, not an exact figure) rather than guessing.
            deletedPunch = 0;
            protectedPunch = eligiblePunch;
        }

        long deletedAudit = auditLogRepository.deleteByTimestampBefore(auditCutoff);

        return new PurgeResult(
                punchCutoff.toLocalDate(), auditCutoff.toLocalDate(), eligiblePunch, eligibleAudit,
                deletedPunch, deletedAudit, protectedPunch);
    }
}
