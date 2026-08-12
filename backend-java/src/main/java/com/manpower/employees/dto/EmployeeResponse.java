package com.manpower.employees.dto;

import com.manpower.employees.entity.EmploymentStatus;
import java.time.LocalDate;
import java.util.UUID;

/**
 * nationalId is deliberately excluded -- PII never returned via the API, matching the
 * Django project's serializer. userId is nullable (an employee record can predate
 * account provisioning) and exists so the admin RoleAssignment screen can resolve
 * "this employee" to "this account" without a separate lookup endpoint.
 */
public record EmployeeResponse(
        UUID id,
        String employeeNo,
        String name,
        UUID legalEntityId,
        UUID departmentId,
        String departmentName,
        UUID jobGroupId,
        UUID managerId,
        LocalDate hireDate,
        LocalDate terminationDate,
        EmploymentStatus employmentStatus,
        boolean active,
        UUID userId) {
}
