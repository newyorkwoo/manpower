package com.manpower.leave.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.manpower.AbstractIntegrationTest;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.service.EmployeeService;
import com.manpower.leave.entity.LeaveType;
import com.manpower.leave.repository.LeaveBalanceRepository;
import com.manpower.leave.repository.LeaveTypeRepository;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class AnnualLeaveSyncServiceTest extends AbstractIntegrationTest {

    @Autowired
    private AnnualLeaveSyncService annualLeaveSyncService;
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
    void runningTwiceDoesNotCreateDuplicateBalanceRows() {
        leaveTypeRepository.save(new LeaveType(AnnualLeaveSyncService.ANNUAL_LEAVE_TYPE_CODE, "特休"));
        Employee employee = employeeHiredYearsAgo(2);

        var firstRun = annualLeaveSyncService.syncAnnualLeaveBalances(employee, LocalDate.now());
        var secondRun = annualLeaveSyncService.syncAnnualLeaveBalances(employee, LocalDate.now());

        assertThat(firstRun).isNotEmpty();
        assertThat(secondRun).isEmpty();
    }

    @Test
    void raisesWhenNoAnnualLeaveTypeIsConfigured() {
        Employee employee = employeeHiredYearsAgo(2);

        assertThatThrownBy(() -> annualLeaveSyncService.syncAnnualLeaveBalances(employee, LocalDate.now()))
                .isInstanceOf(AnnualLeaveTypeNotConfiguredException.class);
    }

    private Employee employeeHiredYearsAgo(int years) {
        LegalEntity le = legalEntityRepository.save(new LegalEntity("SYNC-LE-" + System.nanoTime() % 100000, "Co", "12345678"));
        Department dept = departmentRepository.save(new Department(le, "SYNC-D-" + System.nanoTime() % 100000, "Dept"));
        return employeeService.create(new EmployeeCreateRequest(
                "SYNC-E-" + System.nanoTime() % 100000, "Employee", "A" + (100000000 + (System.nanoTime() % 900000000)),
                le.getId(), dept.getId(), null, null, LocalDate.now().minusYears(years)));
    }
}
