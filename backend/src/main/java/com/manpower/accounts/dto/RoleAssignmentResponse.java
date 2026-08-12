package com.manpower.accounts.dto;

import com.manpower.accounts.entity.Role;
import com.manpower.accounts.entity.ScopeType;
import java.time.LocalDate;
import java.util.UUID;

public record RoleAssignmentResponse(
        UUID id,
        UUID userId,
        String employeeNo,
        Role role,
        ScopeType scopeType,
        UUID legalEntityId,
        UUID departmentId,
        LocalDate effectiveFrom,
        LocalDate effectiveTo) {
}
