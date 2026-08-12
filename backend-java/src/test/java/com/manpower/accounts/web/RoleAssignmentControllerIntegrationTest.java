package com.manpower.accounts.web;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.Role;
import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.ScopeType;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.RoleAssignmentRepository;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.common.security.JwtService;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class RoleAssignmentControllerIntegrationTest extends AbstractIntegrationTest {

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

    @Test
    void adminCanLookUpAUsersRoleAssignmentsByEmployeeNo() throws Exception {
        User admin = userRepository.save(new User("RA-ADMIN-001", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.companyWide(admin, Role.SYSTEM_ADMIN));
        String adminToken = jwtService.issueAccessToken(admin.getId(), List.of("SYSTEM_ADMIN"));

        User target = userRepository.save(new User("RA-TARGET-001", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.self(target, Role.EMPLOYEE));

        mockMvc.perform(get("/api/role-assignments").param("employeeNo", "RA-TARGET-001")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].employeeNo", is("RA-TARGET-001")))
                .andExpect(jsonPath("$[0].scopeType", is(ScopeType.SELF.name())));
    }
}
