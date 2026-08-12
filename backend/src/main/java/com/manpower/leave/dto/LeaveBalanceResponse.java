package com.manpower.leave.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public record LeaveBalanceResponse(
        UUID id,
        UUID employeeId,
        String employeeNo,
        String employeeName,
        UUID leaveTypeId,
        String leaveTypeName,
        LocalDate periodStart,
        LocalDate periodEnd,
        BigDecimal grantedDays,
        BigDecimal usedDays,
        BigDecimal remainingDays) {
}
