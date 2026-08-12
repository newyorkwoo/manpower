package com.manpower.accounts.dto;

import com.manpower.accounts.entity.Role;
import com.manpower.accounts.entity.ScopeType;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record RoleAssignmentRequest(
        @NotNull UUID userId,
        @NotNull Role role,
        @NotNull ScopeType scopeType,
        UUID legalEntityId,
        UUID departmentId) {
}
