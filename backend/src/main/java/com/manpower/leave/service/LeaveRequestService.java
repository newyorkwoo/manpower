package com.manpower.leave.service;

import com.manpower.compliance.service.WorkdaysService;
import com.manpower.employees.entity.Employee;
import com.manpower.leave.entity.LeaveBalance;
import com.manpower.leave.entity.LeaveRequest;
import com.manpower.leave.entity.LeaveRequestStatus;
import com.manpower.leave.entity.LeaveType;
import com.manpower.leave.repository.LeaveBalanceRepository;
import com.manpower.leave.repository.LeaveRequestRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Deliberately has NO dependency on approvals.ApprovalService, even though creating a
 * request needs to start an approval flow -- see LeaveRequestSubmissionService for
 * that half. LeaveRequestApprovalHandler depends on THIS service (for approve/reject),
 * and ApprovalService depends on the handler; if this service also depended on
 * ApprovalService, Spring's bean graph would have an actual circular dependency
 * (approvalService -> leaveRequestApprovalHandler -> leaveRequestService ->
 * approvalService) even though there's no compile-time package cycle. Same split as
 * attendance's PunchCorrectionService (approve/reject, no ApprovalService dependency)
 * vs PunchCorrectionRequestService (create + start flow).
 */
@Service
public class LeaveRequestService {

    private final LeaveRequestRepository leaveRequestRepository;
    private final LeaveBalanceRepository leaveBalanceRepository;
    private final WorkdaysService workdaysService;

    public LeaveRequestService(
            LeaveRequestRepository leaveRequestRepository,
            LeaveBalanceRepository leaveBalanceRepository,
            WorkdaysService workdaysService) {
        this.leaveRequestRepository = leaveRequestRepository;
        this.leaveBalanceRepository = leaveBalanceRepository;
        this.workdaysService = workdaysService;
    }

    /** Sole entry point for the day-count calculation -- the Django project had this called from 3 separate places, each importing the compliance calculator directly. */
    public int countLeaveDays(LocalDate startDate, LocalDate endDate, java.util.UUID legalEntityId) {
        return workdaysService.countWorkingDays(startDate, endDate, legalEntityId);
    }

    public Optional<LeaveBalance> findCurrentBalance(java.util.UUID employeeId, java.util.UUID leaveTypeId, LocalDate asOf) {
        return leaveBalanceRepository.findCurrent(employeeId, leaveTypeId, asOf);
    }

    @Transactional
    public LeaveRequest create(Employee employee, LeaveType leaveType, LocalDate startDate, LocalDate endDate, String reason) {
        int days = countLeaveDays(startDate, endDate, employee.getLegalEntity().getId());
        return leaveRequestRepository.save(
                new LeaveRequest(employee, leaveType, startDate, endDate, BigDecimal.valueOf(days), reason));
    }

    /**
     * If no matching balance record exists, approval proceeds unblocked -- balance
     * configuration is a separate administrative concern and shouldn't fully lock an
     * employee out of requesting leave. But whenever a balance record IS found,
     * insufficient remaining days now blocks approval (see
     * InsufficientLeaveBalanceException's javadoc for why this is new behavior).
     */
    @Transactional
    public LeaveRequest approve(LeaveRequest leaveRequest) {
        Optional<LeaveBalance> balance = findCurrentBalance(
                leaveRequest.getEmployee().getId(), leaveRequest.getLeaveType().getId(), leaveRequest.getStartDate());
        if (balance.isPresent() && balance.get().remainingDays().compareTo(leaveRequest.getDays()) < 0) {
            throw new InsufficientLeaveBalanceException(balance.get().remainingDays(), leaveRequest.getDays());
        }

        leaveRequest.setStatus(LeaveRequestStatus.APPROVED);
        leaveRequestRepository.save(leaveRequest);

        balance.ifPresent(b -> {
            b.setUsedDays(b.getUsedDays().add(leaveRequest.getDays()));
            leaveBalanceRepository.save(b);
        });

        return leaveRequest;
    }

    @Transactional
    public LeaveRequest reject(LeaveRequest leaveRequest) {
        leaveRequest.setStatus(LeaveRequestStatus.REJECTED);
        return leaveRequestRepository.save(leaveRequest);
    }
}
