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
}
