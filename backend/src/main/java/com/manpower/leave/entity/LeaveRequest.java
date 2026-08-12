package com.manpower.leave.entity;

import com.manpower.common.approval.Approvable;
import com.manpower.common.crypto.EncryptedStringConverter;
import com.manpower.common.entity.TimestampedEntity;
import com.manpower.employees.entity.Employee;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * {@code days} is set by leave.service.LeaveRequestService at creation (auto-computed
 * from start/end date via WorkdaysService), never by the client -- same "computed
 * field the entity doesn't own the computation for" pattern as Employee's
 * nationalIdIndex. {@code reason} may contain health-related information (a special
 * category under PIPA §6, e.g. sick/injury leave), hence encrypted at rest.
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "leave_leaverequest")
public class LeaveRequest extends TimestampedEntity implements Approvable {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "leave_type_id", nullable = false)
    private LeaveType leaveType;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal days;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(nullable = false)
    private String reason = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private LeaveRequestStatus status = LeaveRequestStatus.PENDING;

    public LeaveRequest(Employee employee, LeaveType leaveType, LocalDate startDate, LocalDate endDate, BigDecimal days, String reason) {
        this.employee = employee;
        this.leaveType = leaveType;
        this.startDate = startDate;
        this.endDate = endDate;
        this.days = days;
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
        return "%s 請假申請：%s %s~%s（%s 天）".formatted(
                employee.getName(), leaveType.getName(), startDate, endDate, days);
    }
}
