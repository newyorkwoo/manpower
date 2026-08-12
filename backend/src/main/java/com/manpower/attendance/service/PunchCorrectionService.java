package com.manpower.attendance.service;

import com.manpower.attendance.entity.CorrectionAction;
import com.manpower.attendance.entity.PunchCorrectionRequest;
import com.manpower.attendance.entity.PunchCorrectionRequestStatus;
import com.manpower.attendance.entity.PunchRecord;
import com.manpower.attendance.entity.PunchSource;
import com.manpower.attendance.repository.PunchCorrectionRequestRepository;
import com.manpower.attendance.repository.PunchRecordRepository;
import com.manpower.common.audit.ActionType;
import com.manpower.common.audit.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The Approvable callback logic for PunchCorrectionRequest -- called by
 * approvals.ApprovalService (Phase B5) once the flow reaches final approval/rejection.
 * Lives here, not in the entity itself: see common.approval.Approvable's javadoc for
 * why (a JPA entity can't hold a Spring service dependency the way the Django model's
 * on_approved() could via a local import).
 */
@Service
public class PunchCorrectionService {

    private final PunchRecordRepository punchRecordRepository;
    private final PunchCorrectionRequestRepository punchCorrectionRequestRepository;
    private final AuditService auditService;

    public PunchCorrectionService(
            PunchRecordRepository punchRecordRepository,
            PunchCorrectionRequestRepository punchCorrectionRequestRepository,
            AuditService auditService) {
        this.punchRecordRepository = punchRecordRepository;
        this.punchCorrectionRequestRepository = punchCorrectionRequestRepository;
        this.auditService = auditService;
    }

    @Transactional
    public PunchRecord applyCorrection(PunchCorrectionRequest correction, UUID actorId, HttpServletRequest httpRequest) {
        PunchRecord record;
        Map<String, Object> oldValue;
        Map<String, Object> newValue;

        if (correction.getAction() == CorrectionAction.ADD) {
            oldValue = null;
            record = new PunchRecord(
                    correction.getEmployee(), correction.getLocation(), correction.getPunchType(),
                    correction.getLocation().getPoint());
            record.setWithinFence(true);
            record.setAuthorizedLocation(true);
            record.setEffectiveTimestamp(correction.getCorrectedTimestamp());
            record.setSource(PunchSource.MANUAL_CORRECTION);
            record.setDeviceId("MANUAL_CORRECTION");
            record = punchRecordRepository.save(record);
            newValue = Map.of(
                    "punchRecordId", record.getId().toString(),
                    "punchType", record.getPunchType().name(),
                    "effectiveTimestamp", correction.getCorrectedTimestamp().toString(),
                    "location", correction.getLocation().getCode());
        } else {
            record = correction.getTargetPunchRecord();
            oldValue = Map.of("effectiveTimestamp", record.effectiveAt().toString());
            record.setEffectiveTimestamp(correction.getCorrectedTimestamp());
            record.setSource(PunchSource.MANUAL_CORRECTION);
            record = punchRecordRepository.save(record);
            newValue = Map.of("effectiveTimestamp", correction.getCorrectedTimestamp().toString());
        }

        correction.setStatus(PunchCorrectionRequestStatus.APPROVED);
        punchCorrectionRequestRepository.save(correction);

        auditService.record(
                actorId, ActionType.MANUAL_PUNCH_CORRECTION, "PunchRecord", record.getId(),
                oldValue, newValue, correction.getReason(), httpRequest);

        return record;
    }

    @Transactional
    public void rejectCorrection(PunchCorrectionRequest correction) {
        correction.setStatus(PunchCorrectionRequestStatus.REJECTED);
        punchCorrectionRequestRepository.save(correction);
    }
}
