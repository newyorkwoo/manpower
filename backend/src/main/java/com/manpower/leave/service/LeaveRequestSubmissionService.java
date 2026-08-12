package com.manpower.leave.service;

import com.manpower.accounts.entity.User;
import com.manpower.approvals.service.ApprovalService;
import com.manpower.common.approval.ApprovalTargetType;
import com.manpower.employees.entity.Employee;
import com.manpower.leave.entity.LeaveRequest;
import com.manpower.leave.entity.LeaveType;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Save + approval-flow start in one transaction, matching SelfServiceRequestMixin's original behavior. Separate from LeaveRequestService -- see that class's javadoc. */
@Service
public class LeaveRequestSubmissionService {

    private final LeaveRequestService leaveRequestService;
    private final ApprovalService approvalService;

    public LeaveRequestSubmissionService(LeaveRequestService leaveRequestService, ApprovalService approvalService) {
        this.leaveRequestService = leaveRequestService;
        this.approvalService = approvalService;
    }

    @Transactional
    public LeaveRequest submit(User requester, Employee employee, LeaveType leaveType, LocalDate startDate, LocalDate endDate, String reason) {
        LeaveRequest leaveRequest = leaveRequestService.create(employee, leaveType, startDate, endDate, reason);
        approvalService.startApprovalFlow(requester, ApprovalTargetType.LEAVE_REQUEST, leaveRequest.getId(), leaveRequest);
        return leaveRequest;
    }
}
