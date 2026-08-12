package com.manpower.accounts.web;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import tools.jackson.databind.ObjectMapper;
import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.Role;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.RoleAssignmentRepository;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.accounts.service.MfaService;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.employees.service.EmployeeService;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class AuthControllerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleAssignmentRepository roleAssignmentRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private MfaService mfaService;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;

    @Test
    void loginWithCorrectPasswordIssuesTokenPair() throws Exception {
        User user = createUser("LOGIN-OK-001", "correct-password");

        mockMvc.perform(post("/api/auth/token")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new LoginBody("LOGIN-OK-001", "correct-password", null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.refreshToken").exists());
    }

    @Test
    void loginWithWrongPasswordIsUnauthorized() throws Exception {
        createUser("LOGIN-BAD-001", "correct-password");

        mockMvc.perform(post("/api/auth/token")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new LoginBody("LOGIN-BAD-001", "wrong-password", null))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fifthConsecutiveFailureLocksTheAccountEvenWithCorrectPasswordAfterward() throws Exception {
        createUser("LOGIN-LOCK-001", "correct-password");

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/auth/token")
                            .contentType("application/json")
                            .content(objectMapper.writeValueAsString(
                                    new LoginBody("LOGIN-LOCK-001", "wrong-password", null))))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/auth/token")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                new LoginBody("LOGIN-LOCK-001", "correct-password", null))))
                .andExpect(status().isLocked());
    }

    @Test
    void mfaEnabledUserWithoutCodeGetsMfaRequiredFlag() throws Exception {
        User user = createUser("LOGIN-MFA-001", "correct-password");
        String secret = mfaService.generateSecret();
        user.setMfaEnabled(true);
        user.setMfaSecret(secret);
        userRepository.save(user);

        mockMvc.perform(post("/api/auth/token")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                new LoginBody("LOGIN-MFA-001", "correct-password", null))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mfaRequired", is(true)));
    }

    @Test
    void mfaEnabledUserWithCorrectCodeLogsIn() throws Exception {
        User user = createUser("LOGIN-MFA-002", "correct-password");
        String secret = mfaService.generateSecret();
        user.setMfaEnabled(true);
        user.setMfaSecret(secret);
        userRepository.save(user);
        String code = new DefaultCodeGenerator().generate(secret, new SystemTimeProvider().getTime() / 30);

        mockMvc.perform(post("/api/auth/token")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                new LoginBody("LOGIN-MFA-002", "correct-password", code))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists());
    }

    @Test
    void meEndpointRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void meEndpointReturnsActiveRolesForAnAuthenticatedUser() throws Exception {
        User user = createUser("LOGIN-ME-001", "correct-password");
        roleAssignmentRepository.save(RoleAssignment.self(user, Role.EMPLOYEE));

        String body = mockMvc.perform(post("/api/auth/token")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                new LoginBody("LOGIN-ME-001", "correct-password", null))))
                .andReturn().getResponse().getContentAsString();
        String accessToken = objectMapper.readTree(body).get("accessToken").asText();

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employeeNo", is("LOGIN-ME-001")))
                .andExpect(jsonPath("$.activeRoles[0]", is("EMPLOYEE")))
                .andExpect(jsonPath("$.employee", is(nullValue())));
    }

    @Test
    void meEndpointIncludesTheEmployeeRecordWhenTheUserIsOnboarded() throws Exception {
        User user = createUser("LOGIN-ME-002", "correct-password");
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("ME-LE", "Me Co", "12345678"));
        Department department = departmentRepository.save(new Department(legalEntity, "ME-D", "Engineering"));
        Employee employee = employeeService.create(new EmployeeCreateRequest(
                "LOGIN-ME-002", "王小明", "A" + (100000000 + (System.nanoTime() % 900000000)),
                legalEntity.getId(), department.getId(), null, null, LocalDate.of(2022, 1, 1)));
        employee.setUser(user);
        employeeRepository.save(employee);

        String body = mockMvc.perform(post("/api/auth/token")
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                new LoginBody("LOGIN-ME-002", "correct-password", null))))
                .andReturn().getResponse().getContentAsString();
        String accessToken = objectMapper.readTree(body).get("accessToken").asText();

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.employee.name", is("王小明")))
                .andExpect(jsonPath("$.employee.departmentName", is("Engineering")));
    }

    private User createUser(String employeeNo, String password) {
        return userRepository.save(new User(employeeNo, passwordEncoder.encode(password)));
    }

    private record LoginBody(String employeeNo, String password, String mfaCode) {
    }
}
