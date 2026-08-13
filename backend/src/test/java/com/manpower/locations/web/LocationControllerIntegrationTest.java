package com.manpower.locations.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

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
    @Autowired
    private ObjectMapper objectMapper;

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
    void creatingAPolygonFenceLocationRoundTripsTheGeoJsonPolygonShape() throws Exception {
        // Previously there was no GeoJSON (de)serializer at all for Polygon -- this is the
        // first test to ever exercise this path end-to-end.
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("LOC-POLY-LE", "Poly Co", "12345678"));
        User admin = userRepository.save(new User("LOC-POLY-ADMIN", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.companyWide(admin, Role.SUPER_ADMIN));
        String token = jwtService.issueAccessToken(admin.getId(), List.of("SUPER_ADMIN"));

        String body = """
                {
                  "code": "LOC-POLY-1",
                  "name": "Polygon Test Site",
                  "legalEntityId": "%s",
                  "point": {"type": "Point", "coordinates": [121.5645, 25.0330]},
                  "fenceType": "POLYGON",
                  "fencePolygon": {
                    "type": "Polygon",
                    "coordinates": [[[121.5640, 25.0325], [121.5650, 25.0325], [121.5650, 25.0335], [121.5640, 25.0335]]]
                  }
                }
                """.formatted(legalEntity.getId());

        mockMvc.perform(post("/api/locations")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fenceType", org.hamcrest.Matchers.is("POLYGON")))
                .andExpect(jsonPath("$.fencePolygon.type", org.hamcrest.Matchers.is("Polygon")))
                .andExpect(jsonPath("$.fencePolygon.coordinates[0]", org.hamcrest.Matchers.hasSize(5)))
                .andExpect(jsonPath("$.fencePolygon.coordinates[0][0][0]", org.hamcrest.Matchers.closeTo(121.5640, 0.0001)));
    }

    @Test
    void updatingALocationChangesItsFieldsAndDeactivatingItSetsActiveFalse() throws Exception {
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("LOC-UPD-LE", "Update Co", "12345678"));
        User admin = userRepository.save(new User("LOC-UPD-ADMIN", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.companyWide(admin, Role.SUPER_ADMIN));
        String token = jwtService.issueAccessToken(admin.getId(), List.of("SUPER_ADMIN"));

        String createBody = """
                {
                  "code": "LOC-UPD-1",
                  "name": "Original Name",
                  "legalEntityId": "%s",
                  "point": {"type": "Point", "coordinates": [121.5645, 25.0330]},
                  "fenceType": "CIRCLE",
                  "fenceRadiusMeters": 100
                }
                """.formatted(legalEntity.getId());
        String createdJson = mockMvc.perform(post("/api/locations")
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(createBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        JsonNode created = objectMapper.readTree(createdJson);
        String id = created.get("id").asText();

        String updateBody = """
                {
                  "code": "LOC-UPD-1",
                  "name": "Renamed Site",
                  "legalEntityId": "%s",
                  "point": {"type": "Point", "coordinates": [121.5645, 25.0330]},
                  "fenceType": "CIRCLE",
                  "fenceRadiusMeters": 150,
                  "active": true
                }
                """.formatted(legalEntity.getId());
        mockMvc.perform(put("/api/locations/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(updateBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", org.hamcrest.Matchers.is("Renamed Site")))
                .andExpect(jsonPath("$.fenceRadiusMeters", org.hamcrest.Matchers.is(150)));

        mockMvc.perform(delete("/api/locations/" + id).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/locations").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id=='" + id + "')].active", org.hamcrest.Matchers.contains(false)));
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
