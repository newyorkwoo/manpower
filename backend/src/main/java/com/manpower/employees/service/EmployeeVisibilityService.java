package com.manpower.employees.service;

import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.ScopeType;
import com.manpower.accounts.service.ScopeResolutionService;
import com.manpower.employees.entity.Employee;
import com.manpower.organizations.repository.DepartmentRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

/**
 * Employee-visibility extension of accounts.ScopeResolutionService -- the foundation
 * that service lives on, but the Employee-specific Specification only makes sense here
 * (Phase B2) since accounts (Phase B1) has no compile dependency on Employee. Mirrors
 * the Django project's {@code visible_employees_queryset}.
 */
@Service
public class EmployeeVisibilityService {

    private final ScopeResolutionService scopeResolutionService;
    private final DepartmentRepository departmentRepository;

    public EmployeeVisibilityService(
            ScopeResolutionService scopeResolutionService, DepartmentRepository departmentRepository) {
        this.scopeResolutionService = scopeResolutionService;
        this.departmentRepository = departmentRepository;
    }

    public Specification<Employee> visibleTo(UUID actorUserId, LocalDate asOf) {
        List<RoleAssignment> assignments = scopeResolutionService.activeRoleAssignments(actorUserId, asOf);

        if (assignments.stream().anyMatch(ra -> ra.getScopeType() == ScopeType.COMPANY_WIDE)) {
            return (root, query, cb) -> cb.conjunction();
        }

        List<Specification<Employee>> specs = new ArrayList<>();
        for (RoleAssignment ra : assignments) {
            switch (ra.getScopeType()) {
                case LEGAL_ENTITY -> {
                    UUID legalEntityId = ra.getLegalEntityId();
                    specs.add((root, query, cb) -> cb.equal(root.get("legalEntity").get("id"), legalEntityId));
                }
                case DEPARTMENT -> {
                    List<UUID> deptIds = departmentRepository.subtreeIds(ra.getDepartmentId());
                    specs.add((root, query, cb) -> root.get("department").get("id").in(deptIds));
                }
                case SELF -> specs.add((root, query, cb) -> cb.equal(root.get("user").get("id"), actorUserId));
                case COMPANY_WIDE -> {
                    // handled by the short-circuit above
                }
            }
        }

        if (specs.isEmpty()) {
            // No active role assignment at all: fail closed, matches nothing.
            return (root, query, cb) -> cb.disjunction();
        }
        return specs.stream().reduce(Specification::or).orElseThrow();
    }
}
