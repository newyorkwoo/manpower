package com.manpower.leave.dto;

import com.manpower.compliance.entity.DayType;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public record OvertimeRequestCreateRequest(
        @NotNull LocalDate date,
        @NotNull LocalTime startTime,
        @NotNull LocalTime endTime,
        @NotNull BigDecimal hours,
        @NotNull DayType dayType,
        String reason) {
}
