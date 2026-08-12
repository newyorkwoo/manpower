package com.manpower.reports;

import static org.assertj.core.api.Assertions.assertThat;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.Role;
import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.RoleAssignmentRepository;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.service.EmployeeService;
import com.manpower.leave.entity.LeaveRequest;
import com.manpower.leave.entity.LeaveRequestStatus;
import com.manpower.leave.entity.LeaveType;
import com.manpower.leave.repository.LeaveRequestRepository;
import com.manpower.leave.repository.LeaveTypeRepository;
import com.manpower.leave.service.LeaveRequestService;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import com.manpower.reports.service.ReportService;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class ReportServiceTest extends AbstractIntegrationTest {

    @Autowired
    private ReportService reportService;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private LeaveTypeRepository leaveTypeRepository;
    @Autowired
    private LeaveRequestRepository leaveRequestRepository;
    @Autowired
    private LeaveRequestService leaveRequestService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleAssignmentRepository roleAssignmentRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void aLeaveRequestSpanningTwoMonthsIsSplitAcrossBothMonthlyReports() {
        LegalEntity le = legalEntityRepository.save(new LegalEntity("RPT-LE-1", "Co", "12345678"));
        Department dept = departmentRepository.save(new Department(le, "RPT-D-1", "Dept"));
        Employee employee = employeeService.create(new EmployeeCreateRequest(
                "RPT-E-1", "Report Employee", "A123456781", le.getId(), dept.getId(), null, null, LocalDate.of(2020, 1, 1)));
        LeaveType leaveType = leaveTypeRepository.save(new LeaveType("RPT-TYPE-1", "特休"));

        // 2026-05-28 through 2026-06-02: straddles May/June. The stored `days` value
        // is deliberately wrong/unused here -- the report recomputes working days per
        // month-overlap segment rather than trusting it, so the reference total below
        // (computed the same way, over the full range) is the actual source of truth,
        // not a hand-verified calendar count.
        LeaveRequest request = new LeaveRequest(
                employee, leaveType, LocalDate.of(2026, 5, 28), LocalDate.of(2026, 6, 2), new BigDecimal("-1"), "test");
        request.setStatus(LeaveRequestStatus.APPROVED);
        leaveRequestRepository.save(request);

        User admin = adminUser();

        var mayRows = reportService.buildMonthlyAttendanceRows(admin.getId(), 2026, 5);
        var juneRows = reportService.buildMonthlyAttendanceRows(admin.getId(), 2026, 6);

        BigDecimal mayLeaveDays = mayRows.stream()
                .filter(r -> r.employeeId().equals(employee.getId())).findFirst().orElseThrow().leaveDays();
        BigDecimal juneLeaveDays = juneRows.stream()
                .filter(r -> r.employeeId().equals(employee.getId())).findFirst().orElseThrow().leaveDays();

        int expectedTotal = leaveRequestService.countLeaveDays(
                LocalDate.of(2026, 5, 28), LocalDate.of(2026, 6, 2), le.getId());

        // Old (broken) behavior would show the full total in May and 0 in June.
        assertThat(mayLeaveDays).isGreaterThan(BigDecimal.ZERO);
        assertThat(juneLeaveDays).isGreaterThan(BigDecimal.ZERO);
        assertThat(mayLeaveDays.add(juneLeaveDays)).isEqualByComparingTo(BigDecimal.valueOf(expectedTotal).setScale(2));
    }

    @Test
    void aLeaveRequestEntirelyOutsideTheReportedMonthContributesNothing() {
        LegalEntity le = legalEntityRepository.save(new LegalEntity("RPT-LE-2", "Co", "12345678"));
        Department dept = departmentRepository.save(new Department(le, "RPT-D-2", "Dept"));
        Employee employee = employeeService.create(new EmployeeCreateRequest(
                "RPT-E-2", "Report Employee 2", "A123456782", le.getId(), dept.getId(), null, null, LocalDate.of(2020, 1, 1)));
        LeaveType leaveType = leaveTypeRepository.save(new LeaveType("RPT-TYPE-2", "特休"));

        LeaveRequest request = new LeaveRequest(
                employee, leaveType, LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 12), new BigDecimal("3"), "test");
        request.setStatus(LeaveRequestStatus.APPROVED);
        leaveRequestRepository.save(request);

        User admin = adminUser();
        var augustRows = reportService.buildMonthlyAttendanceRows(admin.getId(), 2026, 8);

        BigDecimal augustLeaveDays = augustRows.stream()
                .filter(r -> r.employeeId().equals(employee.getId())).findFirst().orElseThrow().leaveDays();
        assertThat(augustLeaveDays).isEqualByComparingTo("0.00");
    }

    private User adminUser() {
        User admin = userRepository.save(new User("RPT-ADMIN-" + System.nanoTime() % 100000, passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.companyWide(admin, Role.SUPER_ADMIN));
        return admin;
    }
}
