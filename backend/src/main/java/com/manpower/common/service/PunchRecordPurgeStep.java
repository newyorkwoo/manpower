package com.manpower.common.service;

import com.manpower.attendance.repository.PunchRecordRepository;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Split out of RetentionPurgeService specifically so a foreign-key failure here (a
 * punch still referenced by a PunchCorrectionRequest) doesn't poison the OUTER
 * transaction/AuditLog deletion. REQUIRES_NEW gives this its own transaction/connection.
 *
 * Deliberately does NOT catch the failure here: once Postgres aborts a transaction
 * mid-statement, the underlying connection is unusable for anything else in that same
 * transaction regardless of whether the Java exception is caught -- Hibernate marks
 * the transaction rollback-only as soon as it sees the SQLException, so catching
 * DataIntegrityViolationException inside this method and returning normally still
 * leads to UnexpectedRollbackException when Spring's AOP advice tries to commit
 * afterward. Letting it propagate lets Spring cleanly roll back and close THIS
 * transaction before the caller (RetentionPurgeService, outside any transaction of its
 * own) catches it in an unpoisoned state.
 */
@Service
public class PunchRecordPurgeStep {

    private final PunchRecordRepository punchRecordRepository;

    public PunchRecordPurgeStep(PunchRecordRepository punchRecordRepository) {
        this.punchRecordRepository = punchRecordRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public long attemptDelete(OffsetDateTime cutoff) {
        return punchRecordRepository.deleteByTimestampBefore(cutoff);
    }
}
