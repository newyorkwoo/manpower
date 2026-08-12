package com.manpower.reports.dto;

import com.manpower.compliance.entity.DayType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public record OvertimePayrollRow(
        String employeeNo, String name, LocalDate date, LocalTime startTime, LocalTime endTime,
        BigDecimal hours, DayType dayType, BigDecimal totalPayMultiplier) {
}
