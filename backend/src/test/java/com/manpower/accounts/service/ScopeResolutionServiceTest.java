package com.manpower.accounts.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.Role;
import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.ScopeType;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.RoleAssignmentRepository;
import com.manpower.accounts.repository.UserRepository;
import java.time.LocalDate;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class ScopeResolutionServiceTest extends AbstractIntegrationTest {

    @Autowired
    private ScopeResolutionService scopeResolutionService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleAssignmentRepository roleAssignmentRepository;
    @Autowired
    private DataSource dataSource;

    /**
     * organizations entities don't exist until Phase B2; accounts_roleassignment's
     * legal_entity_id/department_id FK constraints still require a real row to point
     * at, so tests exercising those scopes insert a minimal placeholder row directly.
     */
    private UUID insertLegalEntity(JdbcTemplate jdbc) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO organizations_legalentity "
                        + "(id, created_at, updated_at, effective_from, code, name, tax_id, "
                        + "labor_insurance_unit_code, address, is_active) "
                        + "VALUES (?, now(), now(), current_date, ?, 'Test LE', '12345678', 'X', '', true)",
                id, "LE-" + id.toString().substring(0, 8));
        return id;
    }

    private UUID insertDepartment(JdbcTemplate jdbc, UUID legalEntityId) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO organizations_department "
                        + "(id, created_at, updated_at, effective_from, legal_entity_id, code, name, is_active) "
                        + "VALUES (?, now(), now(), current_date, ?, ?, 'Test Dept', true)",
                id, legalEntityId, "DEPT-" + id.toString().substring(0, 8));
        return id;
    }

    @Test
    void companyWideSuperAdminIsUnrestricted() {
        User user = userRepository.save(new User("SA-001", "x"));
        roleAssignmentRepository.save(RoleAssignment.companyWide(user, Role.SUPER_ADMIN));

        assertThat(scopeResolutionService.isAdmin(user.getId(), LocalDate.now())).isTrue();
        assertThat(scopeResolutionService.adminLegalEntityScope(user.getId(), LocalDate.now()).unrestricted()).isTrue();
    }

    @Test
    void legalEntityScopedSystemAdminIsRestrictedToThatLegalEntity() {
        User user = userRepository.save(new User("SA-002", "x"));
        UUID legalEntityId = insertLegalEntity(new JdbcTemplate(dataSource));
        roleAssignmentRepository.save(RoleAssignment.forLegalEntity(user, Role.SYSTEM_ADMIN, legalEntityId));

        var scope = scopeResolutionService.adminLegalEntityScope(user.getId(), LocalDate.now());

        assertThat(scope.unrestricted()).isFalse();
        assertThat(scope.legalEntityIds()).containsExactly(legalEntityId);
    }

    @Test
    void deptManagerIsManagerButNotAdmin() {
        User user = userRepository.save(new User("DM-001", "x"));
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID departmentId = insertDepartment(jdbc, insertLegalEntity(jdbc));
        roleAssignmentRepository.save(RoleAssignment.forDepartment(user, Role.DEPT_MANAGER, departmentId));

        assertThat(scopeResolutionService.isManager(user.getId(), LocalDate.now())).isTrue();
        assertThat(scopeResolutionService.isAdmin(user.getId(), LocalDate.now())).isFalse();
    }

    @Test
    void plainEmployeeIsNeitherManagerNorAdmin() {
        User user = userRepository.save(new User("EMP-001", "x"));
        roleAssignmentRepository.save(RoleAssignment.self(user, Role.EMPLOYEE));

        assertThat(scopeResolutionService.isManager(user.getId(), LocalDate.now())).isFalse();
        assertThat(scopeResolutionService.isAdmin(user.getId(), LocalDate.now())).isFalse();
    }

    @Test
    void expiredRoleAssignmentIsNotActive() {
        User user = userRepository.save(new User("EXP-001", "x"));
        RoleAssignment assignment = RoleAssignment.companyWide(user, Role.SUPER_ADMIN);
        assignment.setEffectiveFrom(LocalDate.now().minusDays(30));
        assignment.setEffectiveTo(LocalDate.now().minusDays(1));
        roleAssignmentRepository.save(assignment);

        assertThat(scopeResolutionService.isAdmin(user.getId(), LocalDate.now())).isFalse();
    }
}
