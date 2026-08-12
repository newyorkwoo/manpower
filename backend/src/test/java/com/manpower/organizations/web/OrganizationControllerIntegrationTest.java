package com.manpower.organizations.web;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.Role;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.RoleAssignmentRepository;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.common.security.JwtService;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class OrganizationControllerIntegrationTest extends AbstractIntegrationTest {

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
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;

    @Test
    void legalEntitiesAndDepartmentsAreListedForAnyAuthenticatedUser() throws Exception {
        User user = userRepository.save(new User("ORG-USER-001", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.self(user, Role.EMPLOYEE));
        String token = jwtService.issueAccessToken(user.getId(), List.of("EMPLOYEE"));

        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("ORG-LE", "Org Co", "12345678"));
        Department department = departmentRepository.save(new Department(legalEntity, "ORG-D", "Engineering"));

        mockMvc.perform(get("/api/legal-entities").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/departments")
                        .param("legalEntityId", legalEntity.getId().toString())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name", is("Engineering")))
                .andExpect(jsonPath("$[0].id", is(department.getId().toString())));
    }
}
