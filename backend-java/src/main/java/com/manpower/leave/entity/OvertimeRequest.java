package com.manpower.leave.entity;

import com.manpower.common.approval.Approvable;
import com.manpower.common.entity.TimestampedEntity;
import com.manpower.compliance.entity.DayType;
import com.manpower.employees.entity.Employee;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * payMultiplierBreakdown/totalPayMultiplier are computed once at creation time (like a
 * payroll snapshot) by leave.service.OvertimeRequestService, via
 * compliance.service.OvertimePayCalculator -- deliberately NOT recomputed later, so an
 * existing request's rate doesn't silently shift if the law/calculation changes.
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "leave_overtimerequest")
public class OvertimeRequest extends TimestampedEntity implements Approvable {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Column(nullable = false)
    private LocalDate date;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalTime endTime;

    @Column(nullable = false, precision = 4, scale = 2)
    private BigDecimal hours;

    @Enumerated(EnumType.STRING)
    @Column(name = "day_type", nullable = false, length = 16)
    private DayType dayType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "pay_multiplier_breakdown", nullable = false)
    private List<Map<String, String>> payMultiplierBreakdown = List.of();

    @Column(name = "total_pay_multiplier", precision = 6, scale = 3)
    private BigDecimal totalPayMultiplier;

    @Column(nullable = false)
    private String reason = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private OvertimeRequestStatus status = OvertimeRequestStatus.PENDING;

    public OvertimeRequest(Employee employee, LocalDate date, LocalTime startTime, LocalTime endTime, BigDecimal hours, DayType dayType, String reason) {
        this.employee = employee;
        this.date = date;
        this.startTime = startTime;
        this.endTime = endTime;
        this.hours = hours;
        this.dayType = dayType;
        this.reason = reason == null ? "" : reason;
    }

    @Override
    public UUID getEmployeeId() {
        return employee.getId();
    }

    @Override
    public int getApprovalLevelsRequired() {
        return 1;
    }

    @Override
    public String getApprovalSummary() {
        return "%s 加班申請：%s %s~%s（%s 小時，%s）".formatted(
                employee.getName(), date, startTime, endTime, hours, dayType);
    }
}
