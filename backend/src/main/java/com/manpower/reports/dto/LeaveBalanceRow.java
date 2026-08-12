package com.manpower.reports.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record LeaveBalanceRow(
        String employeeNo, String name, String leaveType, LocalDate periodStart, LocalDate periodEnd,
        BigDecimal grantedDays, BigDecimal usedDays, BigDecimal remainingDays) {
}
