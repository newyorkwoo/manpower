package com.manpower.leave.dto;

import com.manpower.leave.entity.LeaveRequestStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record LeaveRequestResponse(
        UUID id, UUID employeeId, UUID leaveTypeId, LocalDate startDate, LocalDate endDate,
        BigDecimal days, String reason, LeaveRequestStatus status) {
}
