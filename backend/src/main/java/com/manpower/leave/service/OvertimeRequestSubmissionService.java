package com.manpower.leave.service;

import com.manpower.accounts.entity.User;
import com.manpower.approvals.service.ApprovalService;
import com.manpower.common.approval.ApprovalTargetType;
import com.manpower.compliance.entity.DayType;
import com.manpower.employees.entity.Employee;
import com.manpower.leave.entity.OvertimeRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OvertimeRequestSubmissionService {

    private final OvertimeRequestService overtimeRequestService;
    private final ApprovalService approvalService;

    public OvertimeRequestSubmissionService(OvertimeRequestService overtimeRequestService, ApprovalService approvalService) {
        this.overtimeRequestService = overtimeRequestService;
        this.approvalService = approvalService;
    }

    @Transactional
    public OvertimeRequest submit(
            User requester, Employee employee, LocalDate date, LocalTime startTime, LocalTime endTime, BigDecimal hours, DayType dayType, String reason) {
        OvertimeRequest request = overtimeRequestService.create(employee, date, startTime, endTime, hours, dayType, reason);
        approvalService.startApprovalFlow(requester, ApprovalTargetType.OVERTIME_REQUEST, request.getId(), request);
        return request;
    }
}
