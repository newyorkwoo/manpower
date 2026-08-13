package com.manpower.common.audit;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.Role;
import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.RoleAssignmentRepository;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.common.security.JwtService;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.employees.service.EmployeeService;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class AuditLogControllerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private RoleAssignmentRepository roleAssignmentRepository;
    @Autowired
    private AuditService auditService;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;

    @Test
    void nonAdminCannotViewAuditLogs() throws Exception {
        User employee = userRepository.save(new User("AUDIT-EMP-001", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.self(employee, Role.EMPLOYEE));
        String token = jwtService.issueAccessToken(employee.getId(), List.of("EMPLOYEE"));

        mockMvc.perform(get("/api/audit-logs").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminSeesAuditEntriesNewestFirst() throws Exception {
        User admin = userRepository.save(new User("AUDIT-ADMIN-001", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.companyWide(admin, Role.SYSTEM_ADMIN));
        String token = jwtService.issueAccessToken(admin.getId(), List.of("SYSTEM_ADMIN"));

        auditService.record(admin.getId(), ActionType.DATA_EXPORT, "Employee", UUID.randomUUID(),
                null, Map.of("note", "first"), "test entry one", null);
        auditService.record(admin.getId(), ActionType.DATA_EXPORT, "Employee", UUID.randomUUID(),
                null, Map.of("note", "second"), "test entry two", null);

        mockMvc.perform(get("/api/audit-logs").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].reason", org.hamcrest.Matchers.is("test entry two")));
    }

    @Test
    void actorNameResolvesToTheLinkedEmployeesNameAndEmployeeNo() throws Exception {
        User admin = userRepository.save(new User("AUDIT-ADMIN-002", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.companyWide(admin, Role.SYSTEM_ADMIN));
        String token = jwtService.issueAccessToken(admin.getId(), List.of("SYSTEM_ADMIN"));

        LegalEntity le = legalEntityRepository.save(new LegalEntity("AUDIT-LE-1", "Co", "12345678"));
        Department dept = departmentRepository.save(new Department(le, "AUDIT-D-1", "Dept"));
        Employee employee = employeeService.create(new EmployeeCreateRequest(
                "AUDIT-ADMIN-002", "稽核測試員工", "A123456799", le.getId(), dept.getId(), null, null, LocalDate.of(2022, 1, 1)));
        employee.setUser(admin);
        employeeRepository.save(employee);

        auditService.record(admin.getId(), ActionType.DATA_EXPORT, "Employee", UUID.randomUUID(),
                null, Map.of("note", "third"), "test entry three", null);

        mockMvc.perform(get("/api/audit-logs").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].actorName", org.hamcrest.Matchers.is("稽核測試員工（AUDIT-ADMIN-002）")));
    }
}
