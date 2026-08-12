package com.manpower.accounts.entity;

import com.manpower.common.entity.EffectiveDateEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * legalEntityId/departmentId are plain UUID columns rather than {@code @ManyToOne} to
 * organizations entities -- accounts (Phase B1) intentionally has no compile-time
 * dependency on organizations (Phase B2), mirroring the Django project's own app
 * boundary (accounts/selectors.py only ever compares these as opaque ids in WHERE
 * clauses, never loads the related row). The DB-level XOR check constraint
 * (accounts_roleassignment_scope_consistency, in the Flyway baseline) is the actual
 * enforcement; the constructor below just prevents constructing an inconsistent
 * instance from application code in the first place.
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "accounts_roleassignment")
public class RoleAssignment extends EffectiveDateEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope_type", nullable = false, length = 16)
    private ScopeType scopeType;

    @Column(name = "legal_entity_id")
    private UUID legalEntityId;

    @Column(name = "department_id")
    private UUID departmentId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "granted_by_id")
    private User grantedBy;

    @Column(name = "granted_at", nullable = false)
    private OffsetDateTime grantedAt = OffsetDateTime.now();

    private RoleAssignment(User user, Role role, ScopeType scopeType, UUID legalEntityId, UUID departmentId) {
        this.user = user;
        this.role = role;
        this.scopeType = scopeType;
        this.legalEntityId = legalEntityId;
        this.departmentId = departmentId;
    }

    public static RoleAssignment companyWide(User user, Role role) {
        return new RoleAssignment(user, role, ScopeType.COMPANY_WIDE, null, null);
    }

    public static RoleAssignment forLegalEntity(User user, Role role, UUID legalEntityId) {
        return new RoleAssignment(user, role, ScopeType.LEGAL_ENTITY, legalEntityId, null);
    }

    public static RoleAssignment forDepartment(User user, Role role, UUID departmentId) {
        return new RoleAssignment(user, role, ScopeType.DEPARTMENT, null, departmentId);
    }

    public static RoleAssignment self(User user, Role role) {
        return new RoleAssignment(user, role, ScopeType.SELF, null, null);
    }
}
