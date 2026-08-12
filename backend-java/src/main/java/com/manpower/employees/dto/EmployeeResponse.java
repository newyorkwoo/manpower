package com.manpower.employees.dto;

import com.manpower.employees.entity.EmploymentStatus;
import java.time.LocalDate;
import java.util.UUID;

/** nationalId is deliberately excluded -- PII never returned via the API, matching the Django project's serializer. */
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
        boolean active) {
}
