package com.manpower.employees.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

public record EmployeeCreateRequest(
        @NotBlank String employeeNo,
        @NotBlank String name,
        @NotBlank String nationalId,
        @NotNull UUID legalEntityId,
        @NotNull UUID departmentId,
        UUID jobGroupId,
        UUID managerId,
        @NotNull LocalDate hireDate) {
}
