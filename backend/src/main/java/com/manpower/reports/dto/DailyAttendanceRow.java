package com.manpower.reports.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record DailyAttendanceRow(
        UUID employeeId, String employeeNo, String name, String department,
        LocalDate date, OffsetDateTime clockInTime, OffsetDateTime clockOutTime,
        BigDecimal workedHours, int anomalyCount) {
}
