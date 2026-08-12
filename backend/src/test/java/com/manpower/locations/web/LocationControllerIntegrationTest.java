package com.manpower.locations.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.Role;
import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.RoleAssignmentRepository;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.common.security.JwtService;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class LocationControllerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleAssignmentRepository roleAssignmentRepository;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    @Test
    void creatingALocationAcceptsAndReturnsGeoJsonPointShape() throws Exception {
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("LOC-API-LE", "API Co", "12345678"));
        User admin = userRepository.save(new User("LOC-API-ADMIN", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.companyWide(admin, Role.SUPER_ADMIN));
        String token = jwtService.issueAccessToken(admin.getId(), List.of("SUPER_ADMIN"));

        String body = """
                {
                  "code": "LOC-API-1",
                  "name": "API Test Site",
                  "address": "Taipei",
                  "legalEntityId": "%s",
                  "point": {"type": "Point", "coordinates": [121.5645, 25.0330]},
                  "fenceType": "CIRCLE",
                  "fenceRadiusMeters": 100
                }
                """.formatted(legalEntity.getId());

        mockMvc.perform(post("/api/locations")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code", org.hamcrest.Matchers.is("LOC-API-1")))
                .andExpect(jsonPath("$.point.type", org.hamcrest.Matchers.is("Point")))
                .andExpect(jsonPath("$.point.coordinates[0]", org.hamcrest.Matchers.closeTo(121.5645, 0.0001)))
                .andExpect(jsonPath("$.point.coordinates[1]", org.hamcrest.Matchers.closeTo(25.0330, 0.0001)));
    }

    @Test
    void nonAdminCannotCreateALocation() throws Exception {
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("LOC-API-LE-2", "API Co 2", "12345678"));
        User user = userRepository.save(new User("LOC-API-PLAIN", passwordEncoder.encode("x")));
        String token = jwtService.issueAccessToken(user.getId(), List.of("EMPLOYEE"));

        String body = """
                {
                  "code": "LOC-API-2",
                  "name": "API Test Site 2",
                  "legalEntityId": "%s",
                  "point": {"type": "Point", "coordinates": [121.5645, 25.0330]},
                  "fenceType": "CIRCLE",
                  "fenceRadiusMeters": 100
                }
                """.formatted(legalEntity.getId());

        mockMvc.perform(post("/api/locations")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void unknownRouteReturns404ForAnAuthenticatedCaller() throws Exception {
        User user = userRepository.save(new User("LOC-API-404", passwordEncoder.encode("x")));
        String token = jwtService.issueAccessToken(user.getId(), List.of("EMPLOYEE"));

        mockMvc.perform(get("/api/does-not-exist").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void unauthenticatedRequestToAnyRouteIsUnauthorizedBeforeRoutingEvenRuns() throws Exception {
        mockMvc.perform(get("/api/does-not-exist")).andExpect(status().isUnauthorized());
    }
}
