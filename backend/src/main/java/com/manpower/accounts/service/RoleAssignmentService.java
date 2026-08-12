package com.manpower.accounts.service;

import com.manpower.accounts.dto.RoleAssignmentRequest;
import com.manpower.accounts.dto.RoleAssignmentResponse;
import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.ScopeType;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.RoleAssignmentRepository;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.common.audit.ActionType;
import com.manpower.common.audit.AuditService;
import com.manpower.common.exception.DomainValidationException;
import com.manpower.common.exception.ResourceNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RoleAssignmentService {

    private final RoleAssignmentRepository roleAssignmentRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public RoleAssignmentService(
            RoleAssignmentRepository roleAssignmentRepository,
            UserRepository userRepository,
            AuditService auditService) {
        this.roleAssignmentRepository = roleAssignmentRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional
    public RoleAssignmentResponse create(UUID actorId, RoleAssignmentRequest request, HttpServletRequest httpRequest) {
        validateScopeConsistency(request.scopeType(), request.legalEntityId(), request.departmentId());

        User target = userRepository.findById(request.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + request.userId()));
        User actor = userRepository.findById(actorId).orElse(null);

        RoleAssignment assignment = switch (request.scopeType()) {
            case COMPANY_WIDE -> RoleAssignment.companyWide(target, request.role());
            case LEGAL_ENTITY -> RoleAssignment.forLegalEntity(target, request.role(), request.legalEntityId());
            case DEPARTMENT -> RoleAssignment.forDepartment(target, request.role(), request.departmentId());
            case SELF -> RoleAssignment.self(target, request.role());
        };
        assignment.setGrantedBy(actor);
        assignment = roleAssignmentRepository.save(assignment);

        auditService.record(
                actorId,
                ActionType.ROLE_ASSIGNMENT_CHANGE,
                "RoleAssignment",
                assignment.getId(),
                null,
                Map.of("role", assignment.getRole().name(), "scopeType", assignment.getScopeType().name(),
                        "userId", target.getId().toString()),
                "",
                httpRequest);

        return toResponse(assignment);
    }

    @Transactional
    public void revoke(UUID actorId, UUID assignmentId, HttpServletRequest httpRequest) {
        RoleAssignment assignment = roleAssignmentRepository.findById(assignmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Role assignment not found: " + assignmentId));
        assignment.setEffectiveTo(LocalDate.now());

        auditService.record(
                actorId,
                ActionType.ROLE_ASSIGNMENT_CHANGE,
                "RoleAssignment",
                assignment.getId(),
                Map.of("effectiveTo", "null"),
                Map.of("effectiveTo", assignment.getEffectiveTo().toString()),
                "revoked",
                httpRequest);
    }

    @Transactional(readOnly = true)
    public List<RoleAssignmentResponse> listForUser(UUID userId) {
        return roleAssignmentRepository.findActiveForUser(userId, LocalDate.now()).stream()
                .map(this::toResponse)
                .toList();
    }

    private void validateScopeConsistency(ScopeType scopeType, UUID legalEntityId, UUID departmentId) {
        boolean valid = switch (scopeType) {
            case COMPANY_WIDE, SELF -> legalEntityId == null && departmentId == null;
            case LEGAL_ENTITY -> legalEntityId != null && departmentId == null;
            case DEPARTMENT -> departmentId != null && legalEntityId == null;
        };
        if (!valid) {
            throw new DomainValidationException(
                    "legalEntityId/departmentId are inconsistent with scopeType " + scopeType);
        }
    }

    private RoleAssignmentResponse toResponse(RoleAssignment assignment) {
        return new RoleAssignmentResponse(
                assignment.getId(),
                assignment.getUser().getId(),
                assignment.getUser().getEmployeeNo(),
                assignment.getRole(),
                assignment.getScopeType(),
                assignment.getLegalEntityId(),
                assignment.getDepartmentId(),
                assignment.getEffectiveFrom(),
                assignment.getEffectiveTo());
    }
}
