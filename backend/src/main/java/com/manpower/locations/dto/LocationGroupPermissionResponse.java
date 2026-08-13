package com.manpower.locations.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record LocationGroupPermissionResponse(
        UUID id,
        UUID locationId,
        UUID departmentId,
        String departmentName,
        UUID jobGroupId,
        String jobGroupName,
        String grantedByEmployeeNo,
        OffsetDateTime grantedAt,
        LocalDate effectiveFrom,
        LocalDate effectiveTo,
        int memberCount) {
}
