package com.manpower.reports;

import static org.assertj.core.api.Assertions.assertThat;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.Role;
import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.RoleAssignmentRepository;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.attendance.dto.PunchRequest;
import com.manpower.attendance.entity.PunchType;
import com.manpower.attendance.service.PunchService;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.service.EmployeeService;
import com.manpower.leave.entity.LeaveRequest;
import com.manpower.leave.entity.LeaveRequestStatus;
import com.manpower.leave.entity.LeaveType;
import com.manpower.leave.repository.LeaveRequestRepository;
import com.manpower.leave.repository.LeaveTypeRepository;
import com.manpower.leave.service.LeaveRequestService;
import com.manpower.locations.entity.EmployeeLocationPermission;
import com.manpower.locations.entity.GrantType;
import com.manpower.locations.entity.Location;
import com.manpower.locations.entity.PermissionSource;
import com.manpower.locations.geo.GeoPoints;
import com.manpower.locations.repository.EmployeeLocationPermissionRepository;
import com.manpower.locations.repository.LocationRepository;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import com.manpower.reports.service.ReportService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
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
    @Autowired
    private PunchService punchService;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private EmployeeLocationPermissionRepository employeeLocationPermissionRepository;

    private static final org.locationtech.jts.geom.Point CENTER = GeoPoints.of(121.5645, 25.0330);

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

    @Test
    void dailyAttendanceAggregatesClockInAndClockOutForTheSameDay() {
        LegalEntity le = legalEntityRepository.save(new LegalEntity("RPT-LE-3", "Co", "12345678"));
        Department dept = departmentRepository.save(new Department(le, "RPT-D-3", "Dept"));
        Employee employee = employeeService.create(new EmployeeCreateRequest(
                "RPT-E-3", "Report Employee 3", "A123456783", le.getId(), dept.getId(), null, null, LocalDate.of(2020, 1, 1)));
        Location location = locationRepository.save(Location.circleFence(le, "RPT-LOC-3", "Site", CENTER, 100));
        employeeLocationPermissionRepository.save(
                new EmployeeLocationPermission(employee, location, PermissionSource.INDIVIDUAL, GrantType.GRANT));

        punchService.submitPunch(
                employee, UUID.randomUUID(),
                new PunchRequest(location.getId(), PunchType.CLOCK_IN, CENTER, 5.0, "RPT-DEVICE-3", null, false),
                new MockHttpServletRequest());
        punchService.submitPunch(
                employee, UUID.randomUUID(),
                new PunchRequest(location.getId(), PunchType.CLOCK_OUT, CENTER, 5.0, "RPT-DEVICE-3", null, false),
                new MockHttpServletRequest());

        User admin = adminUser();
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Taipei"));
        var rows = reportService.buildDailyAttendanceRows(admin.getId(), today, today);

        var row = rows.stream().filter(r -> r.employeeId().equals(employee.getId())).findFirst().orElseThrow();
        assertThat(row.clockInTime()).isNotNull();
        assertThat(row.clockOutTime()).isNotNull();
        assertThat(row.workedHours()).isNotNull();
        assertThat(row.anomalyCount()).isZero();
    }

    @Test
    void dailyAttendanceExcludesTheLunchBreakGapFromWorkedHours() {
        LegalEntity le = legalEntityRepository.save(new LegalEntity("RPT-LE-5", "Co", "12345678"));
        Department dept = departmentRepository.save(new Department(le, "RPT-D-5", "Dept"));
        Employee employee = employeeService.create(new EmployeeCreateRequest(
                "RPT-E-5", "Report Employee 5", "A123456785", le.getId(), dept.getId(), null, null, LocalDate.of(2020, 1, 1)));
        Location location = locationRepository.save(Location.circleFence(le, "RPT-LOC-5", "Site", CENTER, 100));
        employeeLocationPermissionRepository.save(
                new EmployeeLocationPermission(employee, location, PermissionSource.INDIVIDUAL, GrantType.GRANT));

        // Morning session (09:00-13:00, 4h) + afternoon session (14:00-18:00, 4h), with a
        // 1-hour lunch gap in between that must NOT count as worked time: 8h actually
        // worked, over a 09:00-18:00 (9h) span. Regression test for a bug where
        // workedHours was computed as (last CLOCK_OUT - first CLOCK_IN) = 9h, silently
        // billing the lunch break as worked time.
        submitPunchAt(employee, location, PunchType.CLOCK_IN, today9am());
        submitPunchAt(employee, location, PunchType.CLOCK_OUT, today9am().plusHours(4));
        submitPunchAt(employee, location, PunchType.CLOCK_IN, today9am().plusHours(5));
        submitPunchAt(employee, location, PunchType.CLOCK_OUT, today9am().plusHours(9));

        User admin = adminUser();
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Taipei"));
        var rows = reportService.buildDailyAttendanceRows(admin.getId(), today, today);

        var row = rows.stream().filter(r -> r.employeeId().equals(employee.getId())).findFirst().orElseThrow();
        assertThat(row.workedHours()).isEqualByComparingTo("8.00");
    }

    private static java.time.OffsetDateTime today9am() {
        return LocalDate.now(java.time.ZoneId.of("Asia/Taipei")).atTime(9, 0).atZone(java.time.ZoneId.of("Asia/Taipei")).toOffsetDateTime();
    }

    private void submitPunchAt(Employee employee, Location location, PunchType type, java.time.OffsetDateTime at) {
        var record = punchService.submitPunch(
                employee, UUID.randomUUID(),
                new PunchRequest(location.getId(), type, CENTER, 5.0, "RPT-DEVICE-5", null, false),
                new MockHttpServletRequest());
        record.setEffectiveTimestamp(at);
    }

    @Test
    void dailyAttendanceCountsAnomalousPunchesForTheDay() {
        LegalEntity le = legalEntityRepository.save(new LegalEntity("RPT-LE-4", "Co", "12345678"));
        Department dept = departmentRepository.save(new Department(le, "RPT-D-4", "Dept"));
        Employee employee = employeeService.create(new EmployeeCreateRequest(
                "RPT-E-4", "Report Employee 4", "A123456784", le.getId(), dept.getId(), null, null, LocalDate.of(2020, 1, 1)));
        Location location = locationRepository.save(Location.circleFence(le, "RPT-LOC-4", "Site", CENTER, 100));
        // No EmployeeLocationPermission granted -- the punch is still recorded but flagged anomalous.

        punchService.submitPunch(
                employee, UUID.randomUUID(),
                new PunchRequest(location.getId(), PunchType.CLOCK_IN, CENTER, 5.0, "RPT-DEVICE-4", null, false),
                new MockHttpServletRequest());

        User admin = adminUser();
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Taipei"));
        var rows = reportService.buildDailyAttendanceRows(admin.getId(), today, today);

        var row = rows.stream().filter(r -> r.employeeId().equals(employee.getId())).findFirst().orElseThrow();
        assertThat(row.anomalyCount()).isEqualTo(1);
    }

    private User adminUser() {
        User admin = userRepository.save(new User("RPT-ADMIN-" + System.nanoTime() % 100000, passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.companyWide(admin, Role.SUPER_ADMIN));
        return admin;
    }
}
