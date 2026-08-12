package com.manpower.accounts.dto;

import com.manpower.employees.dto.EmployeeResponse;
import java.util.List;
import java.util.UUID;

/** employee is nullable: an admin-only account (no employee onboarding) still has a valid User to log in with. */
public record MeResponse(
        UUID id,
        String employeeNo,
        List<String> activeRoles,
        boolean mfaEnabled,
        String privacyNoticeAckVersion,
        String privacyNoticeCurrentVersion,
        EmployeeResponse employee) {
}
