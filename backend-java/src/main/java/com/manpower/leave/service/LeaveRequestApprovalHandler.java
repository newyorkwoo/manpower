package com.manpower.leave.service;

import com.manpower.common.approval.Approvable;
import com.manpower.common.approval.ApprovalTargetHandler;
import com.manpower.common.approval.ApprovalTargetType;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.leave.entity.LeaveRequest;
import com.manpower.leave.repository.LeaveRequestRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class LeaveRequestApprovalHandler implements ApprovalTargetHandler {

    private final LeaveRequestRepository leaveRequestRepository;
    private final LeaveRequestService leaveRequestService;

    public LeaveRequestApprovalHandler(LeaveRequestRepository leaveRequestRepository, LeaveRequestService leaveRequestService) {
        this.leaveRequestRepository = leaveRequestRepository;
        this.leaveRequestService = leaveRequestService;
    }

    @Override
    public ApprovalTargetType targetType() {
        return ApprovalTargetType.LEAVE_REQUEST;
    }

    @Override
    public Approvable load(UUID targetId) {
        return findOrThrow(targetId);
    }

    @Override
    public void onApproved(UUID targetId, UUID actorId, HttpServletRequest request) {
        leaveRequestService.approve(findOrThrow(targetId));
    }

    @Override
    public void onRejected(UUID targetId, UUID actorId) {
        leaveRequestService.reject(findOrThrow(targetId));
    }

    private LeaveRequest findOrThrow(UUID targetId) {
        return leaveRequestRepository.findById(targetId)
                .orElseThrow(() -> new ResourceNotFoundException("Leave request not found: " + targetId));
    }
}
