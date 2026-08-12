package com.manpower;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

/**
 * `spring.jpa.open-in-view` is deliberately false (see application.yml). That means
 * every repository call's Hibernate session closes the moment that call returns,
 * unless the calling method carries its own `@Transactional`. A whole class of
 * endpoints that build a response DTO by touching a lazy `@ManyToOne` relation
 * (employee.getDepartment().getName(), record.getEmployee().getName(), etc.) shipped
 * completely broken -- every one of them threw LazyInitializationException on a real
 * HTTP call -- because every integration test exercising them was `@Transactional` at
 * the class level, which keeps one Hibernate session open for the whole test and
 * silently hides exactly this bug. This class is deliberately NOT `@Transactional`,
 * matching how the app actually runs in production, specifically so this class of bug
 * cannot regress unnoticed again. Each repository call here commits on its own.
 */
class OpenInViewLazyLoadingRegressionTest extends AbstractIntegrationTest {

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
    private EmployeeService employeeService;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;

    @Test
    void meEndpointSurvivesARealOutsideOfTestTransactionRequest() throws Exception {
        User user = userRepository.save(new User("OIV-ME-001", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.self(user, Role.EMPLOYEE));
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("OIV-LE-1", "Co", "12345678"));
        Department department = departmentRepository.save(new Department(legalEntity, "OIV-D-1", "Engineering"));
        Employee employee = employeeService.create(new EmployeeCreateRequest(
                "OIV-ME-001", "Lazy Load Test", "A" + (100000000 + (System.nanoTime() % 900000000)),
                legalEntity.getId(), department.getId(), null, null, LocalDate.of(2022, 1, 1)));
        employee.setUser(user);
        employeeRepository.save(employee);

        String token = jwtService.issueAccessToken(user.getId(), List.of("EMPLOYEE"));

        // Not wrapped in @Transactional: this is the exact shape of request that broke
        // in production (fresh HTTP call, no lingering test session).
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employee.departmentName", is("Engineering")));
    }

    @Test
    void employeeListSurvivesARealOutsideOfTestTransactionRequest() throws Exception {
        User admin = userRepository.save(new User("OIV-ADMIN-001", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.companyWide(admin, Role.SYSTEM_ADMIN));
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("OIV-LE-2", "Co", "12345678"));
        Department department = departmentRepository.save(new Department(legalEntity, "OIV-D-2", "Sales"));
        employeeService.create(new EmployeeCreateRequest(
                "OIV-LIST-001", "Lazy List Test", "A" + (100000000 + (System.nanoTime() % 900000000)),
                legalEntity.getId(), department.getId(), null, null, LocalDate.of(2022, 1, 1)));

        String token = jwtService.issueAccessToken(admin.getId(), List.of("SYSTEM_ADMIN"));

        mockMvc.perform(get("/api/employees").param("employeeNo", "OIV-LIST-001").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].departmentName", is("Sales")));
    }

    @Test
    void reportEndpointSurvivesARealOutsideOfTestTransactionRequest() throws Exception {
        User admin = userRepository.save(new User("OIV-REPORT-ADMIN", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.companyWide(admin, Role.SYSTEM_ADMIN));
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("OIV-LE-3", "Co", "12345678"));
        Department department = departmentRepository.save(new Department(legalEntity, "OIV-D-3", "Ops"));
        employeeService.create(new EmployeeCreateRequest(
                "OIV-REPORT-001", "Lazy Report Test", "A" + (100000000 + (System.nanoTime() % 900000000)),
                legalEntity.getId(), department.getId(), null, null, LocalDate.of(2022, 1, 1)));

        String token = jwtService.issueAccessToken(admin.getId(), List.of("SYSTEM_ADMIN"));
        LocalDate now = LocalDate.now();

        mockMvc.perform(get("/api/reports/monthly-attendance")
                        .param("year", String.valueOf(now.getYear()))
                        .param("month", String.valueOf(now.getMonthValue()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void myLocationsSurvivesARealOutsideOfTestTransactionRequest() throws Exception {
        User user = userRepository.save(new User("OIV-LOC-001", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.self(user, Role.EMPLOYEE));
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("OIV-LE-4", "Co", "12345678"));
        Department department = departmentRepository.save(new Department(legalEntity, "OIV-D-4", "Field"));
        Employee employee = employeeService.create(new EmployeeCreateRequest(
                "OIV-LOC-001", "Lazy Location Test", "A" + (100000000 + (System.nanoTime() % 900000000)),
                legalEntity.getId(), department.getId(), null, null, LocalDate.of(2022, 1, 1)));
        employee.setUser(user);
        employeeRepository.save(employee);

        String token = jwtService.issueAccessToken(user.getId(), List.of("EMPLOYEE"));

        // No location permissions granted -- just needs to not blow up with an empty result.
        mockMvc.perform(get("/api/my-locations").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }
}
