package com.manpower.compliance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

public record HolidayRequest(@NotNull UUID legalEntityId, @NotNull LocalDate date, @NotBlank String name) {
}
