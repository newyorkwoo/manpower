package com.manpower.leave.dto;

import com.manpower.compliance.entity.DayType;
import com.manpower.leave.entity.OvertimeRequestStatus;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record OvertimeRequestResponse(
        UUID id, UUID employeeId, LocalDate date, LocalTime startTime, LocalTime endTime,
        BigDecimal hours, DayType dayType, List<Map<String, String>> payMultiplierBreakdown,
        BigDecimal totalPayMultiplier, String reason, OvertimeRequestStatus status) {
}
