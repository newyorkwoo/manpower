package com.manpower.locations.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

/** Exactly one of departmentId/jobGroupId must be set -- validated in LocationGroupPermissionService, mirroring the entity's own XOR-shaped forDepartment/forJobGroup factories. */
public record LocationGroupPermissionRequest(
        @NotNull UUID locationId,
        UUID departmentId,
        UUID jobGroupId) {
}
