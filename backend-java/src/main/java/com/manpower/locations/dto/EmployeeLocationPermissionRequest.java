package com.manpower.locations.dto;

import com.manpower.locations.entity.GrantType;
import com.manpower.locations.entity.PermissionSource;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record EmployeeLocationPermissionRequest(
        @NotNull UUID employeeId,
        @NotNull UUID locationId,
        @NotNull PermissionSource permissionSource,
        @NotNull GrantType grantType,
        boolean primary,
        UUID sourceGroupPermissionId) {
}
