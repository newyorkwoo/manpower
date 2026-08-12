package com.manpower.accounts.web;

import static org.hamcrest.Matchers.is;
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
import dev.samstevens.totp.code.DefaultCodeGenerator;
import dev.samstevens.totp.time.SystemTimeProvider;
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
                .andExpect(jsonPath("$.activeRoles[0]", is("EMPLOYEE")));
    }

    private User createUser(String employeeNo, String password) {
        return userRepository.save(new User(employeeNo, passwordEncoder.encode(password)));
    }

    private record LoginBody(String employeeNo, String password, String mfaCode) {
    }
}
