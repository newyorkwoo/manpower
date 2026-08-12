package com.manpower.leave.entity;

import com.manpower.common.entity.TimestampedEntity;
import com.manpower.employees.entity.Employee;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "leave_leavebalance")
public class LeaveBalance extends TimestampedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "leave_type_id", nullable = false)
    private LeaveType leaveType;

    @Column(name = "period_start", nullable = false)
    private LocalDate periodStart;

    @Column(name = "period_end", nullable = false)
    private LocalDate periodEnd;

    @Column(name = "granted_days", nullable = false, precision = 5, scale = 2)
    private BigDecimal grantedDays;

    @Column(name = "used_days", nullable = false, precision = 5, scale = 2)
    private BigDecimal usedDays = BigDecimal.ZERO;

    public LeaveBalance(Employee employee, LeaveType leaveType, LocalDate periodStart, LocalDate periodEnd, BigDecimal grantedDays) {
        this.employee = employee;
        this.leaveType = leaveType;
        this.periodStart = periodStart;
        this.periodEnd = periodEnd;
        this.grantedDays = grantedDays;
    }

    public BigDecimal remainingDays() {
        return grantedDays.subtract(usedDays);
    }
}
