package com.manpower.leave.service;

import com.manpower.compliance.entity.DayType;
import com.manpower.compliance.service.OvertimePayCalculator;
import com.manpower.employees.entity.Employee;
import com.manpower.leave.entity.OvertimeRequest;
import com.manpower.leave.entity.OvertimeRequestStatus;
import com.manpower.leave.repository.OvertimeRequestRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** No dependency on approvals.ApprovalService -- see LeaveRequestService's javadoc for why (the handler using this service would otherwise form a circular bean dependency). */
@Service
public class OvertimeRequestService {

    private static final int SNAPSHOT_SCALE = 3;

    private final OvertimeRequestRepository overtimeRequestRepository;

    public OvertimeRequestService(OvertimeRequestRepository overtimeRequestRepository) {
        this.overtimeRequestRepository = overtimeRequestRepository;
    }

    @Transactional
    public OvertimeRequest create(
            Employee employee, LocalDate date, LocalTime startTime, LocalTime endTime, BigDecimal hours, DayType dayType, String reason) {
        OvertimeRequest request = new OvertimeRequest(employee, date, startTime, endTime, hours, dayType, reason);

        var breakdown = OvertimePayCalculator.multiplierBreakdown(hours, dayType);
        List<Map<String, String>> snapshot = breakdown.stream()
                .map(item -> Map.of(
                        "hours", item.hours().toString(),
                        "multiplier", item.multiplier().setScale(SNAPSHOT_SCALE, RoundingMode.HALF_UP).toString()))
                .toList();
        BigDecimal total = breakdown.stream()
                .map(item -> item.hours().multiply(item.multiplier()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(SNAPSHOT_SCALE, RoundingMode.HALF_UP);

        request.setPayMultiplierBreakdown(snapshot);
        request.setTotalPayMultiplier(total);
        return overtimeRequestRepository.save(request);
    }

    @Transactional
    public OvertimeRequest approve(OvertimeRequest request) {
        request.setStatus(OvertimeRequestStatus.APPROVED);
        return overtimeRequestRepository.save(request);
    }

    @Transactional
    public OvertimeRequest reject(OvertimeRequest request) {
        request.setStatus(OvertimeRequestStatus.REJECTED);
        return overtimeRequestRepository.save(request);
    }
}
