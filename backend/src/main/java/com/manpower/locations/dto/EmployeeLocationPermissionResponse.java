package com.manpower.locations.dto;

import com.manpower.locations.entity.GrantType;
import com.manpower.locations.entity.PermissionSource;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record EmployeeLocationPermissionResponse(
        UUID id,
        UUID employeeId,
        String employeeNo,
        String employeeName,
        UUID locationId,
        boolean primary,
        PermissionSource permissionSource,
        GrantType grantType,
        UUID sourceGroupPermissionId,
        String grantedByEmployeeNo,
        OffsetDateTime grantedAt,
        LocalDate effectiveFrom,
        LocalDate effectiveTo) {
}
