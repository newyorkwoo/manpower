package com.manpower.attendance.service;

import com.manpower.accounts.entity.User;
import com.manpower.attendance.entity.PunchRecord;
import com.manpower.attendance.repository.PunchRecordRepository;
import com.manpower.common.audit.ActionType;
import com.manpower.common.audit.AuditService;
import com.manpower.common.exception.DomainValidationException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.OffsetDateTime;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AnomalyReviewService {

    private final PunchRecordRepository punchRecordRepository;
    private final AuditService auditService;

    public AnomalyReviewService(PunchRecordRepository punchRecordRepository, AuditService auditService) {
        this.punchRecordRepository = punchRecordRepository;
        this.auditService = auditService;
    }

    @Transactional
    public PunchRecord review(PunchRecord record, User actor, String note, HttpServletRequest httpRequest) {
        if (!record.isAnomaly()) {
            throw new DomainValidationException("此打卡紀錄沒有異常標記，無需審閱。");
        }
        if (record.isReviewed()) {
            throw new DomainValidationException("此打卡紀錄已審閱過。");
        }

        record.setReviewed(true);
        record.setReviewedBy(actor);
        record.setReviewedAt(OffsetDateTime.now());
        record.setReviewNote(note);
        record = punchRecordRepository.save(record);

        auditService.record(
                actor.getId(),
                ActionType.ANOMALY_REVIEWED,
                "PunchRecord",
                record.getId(),
                null,
                Map.of("anomalyReasons", record.getAnomalyReasons(), "note", note),
                note,
                httpRequest);

        return record;
    }
}
