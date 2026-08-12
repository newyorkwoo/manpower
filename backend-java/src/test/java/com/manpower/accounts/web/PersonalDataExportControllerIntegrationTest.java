package com.manpower.accounts.web;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.attendance.entity.PunchRecord;
import com.manpower.attendance.entity.PunchType;
import com.manpower.attendance.repository.PunchRecordRepository;
import com.manpower.common.audit.ActionType;
import com.manpower.common.audit.AuditLogRepository;
import com.manpower.common.security.JwtService;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.employees.service.EmployeeService;
import com.manpower.leave.entity.LeaveRequest;
import com.manpower.leave.entity.LeaveType;
import com.manpower.leave.repository.LeaveRequestRepository;
import com.manpower.leave.repository.LeaveTypeRepository;
import com.manpower.locations.entity.Location;
import com.manpower.locations.geo.GeoPoints;
import com.manpower.locations.repository.LocationRepository;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class PersonalDataExportControllerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private PunchRecordRepository punchRecordRepository;
    @Autowired
    private LeaveTypeRepository leaveTypeRepository;
    @Autowired
    private LeaveRequestRepository leaveRequestRepository;
    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void exportRequiresALinkedEmployeeRecord() throws Exception {
        User user = userRepository.save(new User("EXPORT-NOLINK-001", passwordEncoder.encode("x")));
        String token = jwtService.issueAccessToken(user.getId(), List.of("EMPLOYEE"));

        mockMvc.perform(get("/api/my-data/export").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void exportAggregatesTheCallersOwnRecordsAndWritesAnAuditEntry() throws Exception {
        User user = userRepository.save(new User("EXPORT-OK-001", passwordEncoder.encode("x")));
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("EXPORT-LE", "Export Co", "12345678"));
        Department department = departmentRepository.save(new Department(legalEntity, "EXPORT-D", "Dept"));
        Employee employee = employeeService.create(new EmployeeCreateRequest(
                "EXPORT-OK-001", "匯出測試員工", "A" + (100000000 + (System.nanoTime() % 900000000)),
                legalEntity.getId(), department.getId(), null, null, LocalDate.of(2022, 1, 1)));
        employee.setUser(user);
        employeeRepository.save(employee);

        Location location = locationRepository.save(Location.circleFence(
                legalEntity, "EXPORT-LOC", "Site", GeoPoints.of(121.5, 25.0), 100));
        PunchRecord punchRecord = new PunchRecord(employee, location, PunchType.CLOCK_IN, GeoPoints.of(121.5, 25.0));
        punchRecord.setDeviceId("EXPORT-DEVICE");
        punchRecordRepository.save(punchRecord);

        LeaveType leaveType = leaveTypeRepository.save(new LeaveType("EXPORT-LT", "特休"));
        leaveRequestRepository.save(new LeaveRequest(
                employee, leaveType, LocalDate.of(2026, 8, 10), LocalDate.of(2026, 8, 10), BigDecimal.ONE, "test"));

        String token = jwtService.issueAccessToken(user.getId(), List.of("EMPLOYEE"));

        mockMvc.perform(get("/api/my-data/export").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employee.name", is("匯出測試員工")))
                .andExpect(jsonPath("$.punchRecords.length()", is(1)))
                .andExpect(jsonPath("$.leaveRequests.length()", is(1)))
                .andExpect(jsonPath("$.punchCorrectionRequests.length()", is(0)))
                .andExpect(jsonPath("$.overtimeRequests.length()", is(0)));

        assertThatDataExportAuditEntryExists(employee.getId());
    }

    private void assertThatDataExportAuditEntryExists(java.util.UUID employeeId) {
        boolean found = auditLogRepository.findAll().stream()
                .anyMatch(log -> log.getActionType().equals(ActionType.DATA_EXPORT.name())
                        && employeeId.equals(log.getTargetId()));
        org.assertj.core.api.Assertions.assertThat(found).isTrue();
    }
}
