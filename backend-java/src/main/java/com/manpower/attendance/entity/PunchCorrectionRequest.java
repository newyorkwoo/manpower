package com.manpower.attendance.entity;

import com.manpower.common.approval.Approvable;
import com.manpower.common.entity.TimestampedEntity;
import com.manpower.employees.entity.Employee;
import com.manpower.locations.entity.Location;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "attendance_punchcorrectionrequest")
public class PunchCorrectionRequest extends TimestampedEntity implements Approvable {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private CorrectionAction action;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_punch_record_id")
    private PunchRecord targetPunchRecord;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "location_id", nullable = false)
    private Location location;

    @Enumerated(EnumType.STRING)
    @Column(name = "punch_type", nullable = false, length = 16)
    private PunchType punchType;

    @Column(name = "corrected_timestamp", nullable = false)
    private OffsetDateTime correctedTimestamp;

    @Column(nullable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PunchCorrectionRequestStatus status = PunchCorrectionRequestStatus.PENDING;

    private PunchCorrectionRequest(
            Employee employee, CorrectionAction action, PunchRecord targetPunchRecord,
            Location location, PunchType punchType, OffsetDateTime correctedTimestamp, String reason) {
        this.employee = employee;
        this.action = action;
        this.targetPunchRecord = targetPunchRecord;
        this.location = location;
        this.punchType = punchType;
        this.correctedTimestamp = correctedTimestamp;
        this.reason = reason;
    }

    public static PunchCorrectionRequest add(
            Employee employee, Location location, PunchType punchType, OffsetDateTime correctedTimestamp, String reason) {
        return new PunchCorrectionRequest(employee, CorrectionAction.ADD, null, location, punchType, correctedTimestamp, reason);
    }

    public static PunchCorrectionRequest modify(
            Employee employee, PunchRecord targetPunchRecord, OffsetDateTime correctedTimestamp, String reason) {
        return new PunchCorrectionRequest(
                employee, CorrectionAction.MODIFY, targetPunchRecord, targetPunchRecord.getLocation(),
                targetPunchRecord.getPunchType(), correctedTimestamp, reason);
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
        String actionLabel = action == CorrectionAction.ADD ? "新增缺漏打卡" : "修正既有打卡時間";
        String punchLabel = punchType == PunchType.CLOCK_IN ? "上班" : "下班";
        return "%s 補打卡申請：%s %s @ %s".formatted(
                employee.getName(), actionLabel, punchLabel,
                correctedTimestamp.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")));
    }
}
