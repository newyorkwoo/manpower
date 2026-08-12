package com.manpower.leave.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.manpower.AbstractIntegrationTest;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.service.EmployeeService;
import com.manpower.leave.entity.LeaveBalance;
import com.manpower.leave.entity.LeaveRequest;
import com.manpower.leave.entity.LeaveRequestStatus;
import com.manpower.leave.entity.LeaveType;
import com.manpower.leave.repository.LeaveBalanceRepository;
import com.manpower.leave.repository.LeaveTypeRepository;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class LeaveRequestServiceTest extends AbstractIntegrationTest {

    @Autowired
    private LeaveRequestService leaveRequestService;
    @Autowired
    private LeaveTypeRepository leaveTypeRepository;
    @Autowired
    private LeaveBalanceRepository leaveBalanceRepository;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private EmployeeService employeeService;

    @Test
    void approvingIsBlockedWhenRequestedDaysExceedRemainingBalance() {
        LeaveType leaveType = leaveTypeRepository.save(new LeaveType("LR-TYPE-1", "特休"));
        Employee employee = employee();
        leaveBalanceRepository.save(new LeaveBalance(
                employee, leaveType, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), new BigDecimal("2")));

        // A 5-workday-long request (Mon-Fri) against a 2-day balance.
        LeaveRequest request = new LeaveRequest(
                employee, leaveType, LocalDate.of(2026, 8, 10), LocalDate.of(2026, 8, 14), new BigDecimal("5"), "test");

        assertThatThrownBy(() -> leaveRequestService.approve(request)).isInstanceOf(InsufficientLeaveBalanceException.class);
    }

    @Test
    void approvingSucceedsAndDecrementsBalanceWhenSufficient() {
        LeaveType leaveType = leaveTypeRepository.save(new LeaveType("LR-TYPE-2", "特休"));
        Employee employee = employee();
        LeaveBalance balance = leaveBalanceRepository.save(new LeaveBalance(
                employee, leaveType, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), new BigDecimal("10")));

        LeaveRequest request = new LeaveRequest(
                employee, leaveType, LocalDate.of(2026, 8, 10), LocalDate.of(2026, 8, 14), new BigDecimal("5"), "test");

        leaveRequestService.approve(request);

        assertThat(request.getStatus()).isEqualTo(LeaveRequestStatus.APPROVED);
        var refreshed = leaveBalanceRepository.findById(balance.getId()).orElseThrow();
        assertThat(refreshed.getUsedDays()).isEqualByComparingTo("5");
    }

    @Test
    void approvingProceedsUnblockedWhenNoMatchingBalanceRecordExists() {
        LeaveType leaveType = leaveTypeRepository.save(new LeaveType("LR-TYPE-3", "特休"));
        Employee employee = employee();
        LeaveRequest request = new LeaveRequest(
                employee, leaveType, LocalDate.of(2026, 8, 10), LocalDate.of(2026, 8, 14), new BigDecimal("5"), "test");

        leaveRequestService.approve(request);

        assertThat(request.getStatus()).isEqualTo(LeaveRequestStatus.APPROVED);
    }

    private Employee employee() {
        LegalEntity le = legalEntityRepository.save(new LegalEntity("LR-LE-" + System.nanoTime() % 100000, "Co", "12345678"));
        Department dept = departmentRepository.save(new Department(le, "LR-D-" + System.nanoTime() % 100000, "Dept"));
        return employeeService.create(new EmployeeCreateRequest(
                "LR-E-" + System.nanoTime() % 100000, "Requester", "A" + (100000000 + (System.nanoTime() % 900000000)),
                le.getId(), dept.getId(), null, null, LocalDate.of(2020, 1, 1)));
    }
}
