package com.manpower.leave.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

public record LeaveRequestCreateRequest(@NotNull UUID leaveTypeId, @NotNull LocalDate startDate, @NotNull LocalDate endDate, String reason) {
}
