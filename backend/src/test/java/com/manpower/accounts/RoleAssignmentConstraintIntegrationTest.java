package com.manpower.accounts;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.manpower.AbstractIntegrationTest;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verifies the accounts_roleassignment_scope_consistency CHECK constraint
 * (V1__baseline.sql) itself, not just the RoleAssignment factory methods that prevent
 * constructing an inconsistent instance from application code -- the DB constraint is
 * the real backstop against a future bug or a raw SQL write bypassing the entity layer.
 */
class RoleAssignmentConstraintIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private DataSource dataSource;

    @Test
    @Transactional
    void companyWideScopeWithNoLegalEntityOrDepartmentIsAccepted() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID userId = insertUser(jdbc, "RA-VALID-1");

        assertThatCode(() -> insertRoleAssignment(jdbc, userId, "COMPANY_WIDE", null, null))
                .doesNotThrowAnyException();
    }

    @Test
    @Transactional
    void legalEntityScopeWithBothLegalEntityAndDepartmentSetIsRejected() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID userId = insertUser(jdbc, "RA-INVALID-1");

        assertThatThrownBy(() ->
                        insertRoleAssignment(jdbc, userId, "LEGAL_ENTITY", UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @Transactional
    void departmentScopeWithNeitherLegalEntityNorDepartmentSetIsRejected() {
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        UUID userId = insertUser(jdbc, "RA-INVALID-2");

        assertThatThrownBy(() -> insertRoleAssignment(jdbc, userId, "DEPARTMENT", null, null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID insertUser(JdbcTemplate jdbc, String employeeNo) {
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO accounts_user (id, created_at, updated_at, employee_no, password_hash, is_active) "
                        + "VALUES (?, now(), now(), ?, 'x', true)",
                id, employeeNo);
        return id;
    }

    private void insertRoleAssignment(
            JdbcTemplate jdbc, UUID userId, String scopeType, UUID legalEntityId, UUID departmentId) {
        jdbc.update(
                "INSERT INTO accounts_roleassignment "
                        + "(id, created_at, updated_at, effective_from, user_id, role, scope_type, "
                        + "legal_entity_id, department_id, granted_at) "
                        + "VALUES (?, now(), now(), current_date, ?, 'EMPLOYEE', ?, ?, ?, now())",
                UUID.randomUUID(), userId, scopeType, legalEntityId, departmentId);
    }
}
