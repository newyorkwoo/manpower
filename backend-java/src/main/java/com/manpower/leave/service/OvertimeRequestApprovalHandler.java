package com.manpower.leave.service;

import com.manpower.common.approval.Approvable;
import com.manpower.common.approval.ApprovalTargetHandler;
import com.manpower.common.approval.ApprovalTargetType;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.leave.entity.OvertimeRequest;
import com.manpower.leave.repository.OvertimeRequestRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class OvertimeRequestApprovalHandler implements ApprovalTargetHandler {

    private final OvertimeRequestRepository overtimeRequestRepository;
    private final OvertimeRequestService overtimeRequestService;

    public OvertimeRequestApprovalHandler(OvertimeRequestRepository overtimeRequestRepository, OvertimeRequestService overtimeRequestService) {
        this.overtimeRequestRepository = overtimeRequestRepository;
        this.overtimeRequestService = overtimeRequestService;
    }

    @Override
    public ApprovalTargetType targetType() {
        return ApprovalTargetType.OVERTIME_REQUEST;
    }

    @Override
    public Approvable load(UUID targetId) {
        return findOrThrow(targetId);
    }

    @Override
    public void onApproved(UUID targetId, UUID actorId, HttpServletRequest request) {
        overtimeRequestService.approve(findOrThrow(targetId));
    }

    @Override
    public void onRejected(UUID targetId, UUID actorId) {
        overtimeRequestService.reject(findOrThrow(targetId));
    }

    private OvertimeRequest findOrThrow(UUID targetId) {
        return overtimeRequestRepository.findById(targetId)
                .orElseThrow(() -> new ResourceNotFoundException("Overtime request not found: " + targetId));
    }
}
