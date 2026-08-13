package com.manpower.common.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.Role;
import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.RoleAssignmentRepository;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.common.security.JwtService;
import com.manpower.locations.entity.Location;
import com.manpower.locations.repository.LocationRepository;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verifies TimestampedEntity's createdBy/updatedBy are stamped automatically by the
 * JpaAuditingConfig wiring, end-to-end through a real authenticated HTTP request --
 * SecurityContextHolder is only populated by the JWT filter during an actual request
 * dispatch, so this has to go through MockMvc rather than calling a service directly.
 *
 * Deliberately NOT @Transactional (unlike most integration tests here): the acting
 * user's SecurityContext is only present while its own request is being processed --
 * a real request's controller-level @Transactional commits (flushing @PreUpdate/
 * auditing side effects) BEFORE the security filter chain clears that context at the
 * end of the request. Wrapping this test in one outer @Transactional would make the
 * POST/PUT's inner @Transactional service calls just participate in that never-quite-
 * committing outer transaction instead, deferring the actual flush past the point
 * where any request's SecurityContext is still around to attribute it to -- exactly
 * the class of bug OpenInViewLazyLoadingRegressionTest exists to catch for lazy
 * loading, just showing up here as a flush-timing artifact instead.
 */
class TimestampedEntityAuditingIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleAssignmentRepository roleAssignmentRepository;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JwtService jwtService;

    @Test
    void creatingAndUpdatingALocationStampsTheActingUserAndPreservesTheOriginalCreator() throws Exception {
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("AUD-LE-1", "Audit Co", "12345678"));
        User creator = adminUser("AUD-CREATOR-1");
        User updater = adminUser("AUD-UPDATER-1");

        String createBody = """
                {
                  "code": "AUD-LOC-1",
                  "name": "Original",
                  "legalEntityId": "%s",
                  "point": {"type": "Point", "coordinates": [121.5645, 25.0330]},
                  "fenceType": "CIRCLE",
                  "fenceRadiusMeters": 100
                }
                """.formatted(legalEntity.getId());

        String createResponse = mockMvc.perform(post("/api/locations")
                        .header("Authorization", "Bearer " + jwtService.issueAccessToken(creator.getId(), List.of("SUPER_ADMIN")))
                        .contentType("application/json")
                        .content(createBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID locationId = UUID.fromString(new tools.jackson.databind.ObjectMapper().readTree(createResponse).get("id").asText());

        Location afterCreate = locationRepository.findById(locationId).orElseThrow();
        assertThat(afterCreate.getCreatedBy()).isEqualTo(creator.getId());
        assertThat(afterCreate.getUpdatedBy()).isEqualTo(creator.getId());

        String updateBody = """
                {
                  "code": "AUD-LOC-1",
                  "name": "Renamed",
                  "legalEntityId": "%s",
                  "point": {"type": "Point", "coordinates": [121.5645, 25.0330]},
                  "fenceType": "CIRCLE",
                  "fenceRadiusMeters": 100
                }
                """.formatted(legalEntity.getId());

        mockMvc.perform(put("/api/locations/" + locationId)
                        .header("Authorization", "Bearer " + jwtService.issueAccessToken(updater.getId(), List.of("SUPER_ADMIN")))
                        .contentType("application/json")
                        .content(updateBody))
                .andExpect(status().isOk());

        Location afterUpdate = locationRepository.findById(locationId).orElseThrow();
        assertThat(afterUpdate.getCreatedBy()).isEqualTo(creator.getId());
        assertThat(afterUpdate.getUpdatedBy()).isEqualTo(updater.getId());
    }

    private User adminUser(String employeeNo) {
        User user = userRepository.save(new User(employeeNo, passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.companyWide(user, Role.SUPER_ADMIN));
        return user;
    }
}
