package com.manpower.leave.web;

import com.manpower.accounts.security.CurrentUserService;
import com.manpower.accounts.security.RoleGuard;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.leave.dto.LeaveBalanceAdjustRequest;
import com.manpower.leave.dto.LeaveBalanceResponse;
import com.manpower.leave.entity.LeaveBalance;
import com.manpower.leave.repository.LeaveBalanceRepository;
import com.manpower.leave.service.LeaveBalanceAdjustmentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.transaction.annotation.Transactional;

/** Admin-only leave balance lookup + manual adjustment -- backs Phase F7's admin section, replacing Django Admin's direct-edit path. */
@RestController
@RequestMapping("/api/leave-balances")
public class LeaveBalanceController {

    private final LeaveBalanceRepository leaveBalanceRepository;
    private final LeaveBalanceAdjustmentService leaveBalanceAdjustmentService;
    private final EmployeeRepository employeeRepository;
    private final RoleGuard roleGuard;
    private final CurrentUserService currentUserService;

    public LeaveBalanceController(
            LeaveBalanceRepository leaveBalanceRepository,
            LeaveBalanceAdjustmentService leaveBalanceAdjustmentService,
            EmployeeRepository employeeRepository,
            RoleGuard roleGuard,
            CurrentUserService currentUserService) {
        this.leaveBalanceRepository = leaveBalanceRepository;
        this.leaveBalanceAdjustmentService = leaveBalanceAdjustmentService;
        this.employeeRepository = employeeRepository;
        this.roleGuard = roleGuard;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<LeaveBalanceResponse> listForEmployee(@RequestParam String employeeNo) {
        roleGuard.requireAdmin();
        Employee employee = employeeRepository.findByEmployeeNo(employeeNo)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + employeeNo));
        return leaveBalanceRepository.findByEmployeeIdOrderByPeriodStartDesc(employee.getId()).stream()
                .map(LeaveBalanceController::toResponse)
                .toList();
    }

    @PostMapping("/{id}/adjust")
    @Transactional
    public LeaveBalanceResponse adjust(
            @PathVariable UUID id, @Valid @RequestBody LeaveBalanceAdjustRequest request, HttpServletRequest httpRequest) {
        roleGuard.requireAdmin();
        LeaveBalance balance = leaveBalanceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Leave balance not found: " + id));
        balance = leaveBalanceAdjustmentService.adjust(
                balance, request.grantedDays(), request.usedDays(),
                currentUserService.requireCurrentUserId(), request.reason(), httpRequest);
        return toResponse(balance);
    }

    private static LeaveBalanceResponse toResponse(LeaveBalance b) {
        return new LeaveBalanceResponse(
                b.getId(), b.getEmployee().getId(), b.getEmployee().getEmployeeNo(), b.getEmployee().getName(),
                b.getLeaveType().getId(), b.getLeaveType().getName(), b.getPeriodStart(), b.getPeriodEnd(),
                b.getGrantedDays(), b.getUsedDays(), b.remainingDays());
    }
}
