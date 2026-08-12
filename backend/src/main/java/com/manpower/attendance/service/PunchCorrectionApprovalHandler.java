package com.manpower.attendance.service;

import com.manpower.attendance.entity.PunchCorrectionRequest;
import com.manpower.attendance.repository.PunchCorrectionRequestRepository;
import com.manpower.common.approval.Approvable;
import com.manpower.common.approval.ApprovalTargetHandler;
import com.manpower.common.approval.ApprovalTargetType;
import com.manpower.common.exception.ResourceNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** The attendance-side half of the approvals dependency inversion -- see ApprovalTargetHandler's javadoc. */
@Service
public class PunchCorrectionApprovalHandler implements ApprovalTargetHandler {

    private final PunchCorrectionRequestRepository punchCorrectionRequestRepository;
    private final PunchCorrectionService punchCorrectionService;

    public PunchCorrectionApprovalHandler(
            PunchCorrectionRequestRepository punchCorrectionRequestRepository,
            PunchCorrectionService punchCorrectionService) {
        this.punchCorrectionRequestRepository = punchCorrectionRequestRepository;
        this.punchCorrectionService = punchCorrectionService;
    }

    @Override
    public ApprovalTargetType targetType() {
        return ApprovalTargetType.PUNCH_CORRECTION_REQUEST;
    }

    @Override
    public Approvable load(UUID targetId) {
        return findOrThrow(targetId);
    }

    @Override
    public void onApproved(UUID targetId, UUID actorId, HttpServletRequest request) {
        punchCorrectionService.applyCorrection(findOrThrow(targetId), actorId, request);
    }

    @Override
    public void onRejected(UUID targetId, UUID actorId) {
        punchCorrectionService.rejectCorrection(findOrThrow(targetId));
    }

    private PunchCorrectionRequest findOrThrow(UUID targetId) {
        return punchCorrectionRequestRepository.findById(targetId)
                .orElseThrow(() -> new ResourceNotFoundException("Punch correction request not found: " + targetId));
    }
}
