package com.manpower.accounts.service;

import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.Role;
import com.manpower.accounts.repository.RoleAssignmentRepository;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Foundation that every other module's data-scope filtering builds on -- mirrors the
 * Django project's accounts/selectors.py. Only the parts that don't need
 * organizations/employees entities (not built until Phase B2) live here; department-
 * subtree-aware employee/location visibility is added alongside those entities.
 */
@Service
public class ScopeResolutionService {

    private final RoleAssignmentRepository roleAssignmentRepository;

    public ScopeResolutionService(RoleAssignmentRepository roleAssignmentRepository) {
        this.roleAssignmentRepository = roleAssignmentRepository;
    }

    public List<RoleAssignment> activeRoleAssignments(UUID userId, LocalDate asOf) {
        return roleAssignmentRepository.findActiveForUser(userId, asOf);
    }

    public boolean hasAnyRole(UUID userId, LocalDate asOf, Role... roles) {
        Set<Role> allowed = EnumSet.copyOf(List.of(roles));
        return activeRoleAssignments(userId, asOf).stream().anyMatch(ra -> allowed.contains(ra.getRole()));
    }

    public boolean isAdmin(UUID userId, LocalDate asOf) {
        return hasAnyRole(userId, asOf, Role.SUPER_ADMIN, Role.SYSTEM_ADMIN);
    }

    public boolean isManager(UUID userId, LocalDate asOf) {
        return hasAnyRole(userId, asOf, Role.SUPER_ADMIN, Role.SYSTEM_ADMIN, Role.DEPT_MANAGER);
    }

    /**
     * SUPER_ADMIN/SYSTEM_ADMIN scope resolution used by Location/Holiday-style admin
     * screens: {@code unrestricted} true means company-wide (no legal-entity filter
     * needed at all); otherwise the caller filters to {@code legalEntityIds}.
     */
    public AdminLegalEntityScope adminLegalEntityScope(UUID userId, LocalDate asOf) {
        boolean unrestricted = false;
        Set<UUID> legalEntityIds = new HashSet<>();
        for (RoleAssignment ra : activeRoleAssignments(userId, asOf)) {
            if (ra.getRole() != Role.SUPER_ADMIN && ra.getRole() != Role.SYSTEM_ADMIN) {
                continue;
            }
            if (ra.getScopeType() == com.manpower.accounts.entity.ScopeType.COMPANY_WIDE) {
                unrestricted = true;
            } else if (ra.getScopeType() == com.manpower.accounts.entity.ScopeType.LEGAL_ENTITY) {
                legalEntityIds.add(ra.getLegalEntityId());
            }
        }
        return new AdminLegalEntityScope(unrestricted, legalEntityIds);
    }

    /** Role names for the current moment, suitable for embedding as a JWT claim. */
    public List<String> roleNames(UUID userId) {
        return activeRoleAssignments(userId, LocalDate.now()).stream()
                .map(ra -> ra.getRole().name())
                .distinct()
                .toList();
    }

    public record AdminLegalEntityScope(boolean unrestricted, Set<UUID> legalEntityIds) {
    }
}
