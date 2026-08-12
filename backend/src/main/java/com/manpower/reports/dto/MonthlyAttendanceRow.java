package com.manpower.reports.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record MonthlyAttendanceRow(
        UUID employeeId, String employeeNo, String name, String department,
        int workDays, int anomalyCount, BigDecimal overtimeHours, BigDecimal leaveDays) {
}
