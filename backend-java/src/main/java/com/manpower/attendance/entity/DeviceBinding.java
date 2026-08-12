package com.manpower.attendance.entity;

import com.manpower.accounts.entity.User;
import com.manpower.common.entity.TimestampedEntity;
import com.manpower.employees.entity.Employee;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Max 2 active devices per employee (attendance.service.DeviceBindingService); a
 * device swap needs an admin to unbind the old one, preventing buddy-punching via an
 * uncontrolled third device. The partial unique index (uq_devicebinding_active_device,
 * V1__baseline.sql) is the DB-level backstop this rewrite's advisory-lock fix protects.
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "attendance_devicebinding")
public class DeviceBinding extends TimestampedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Column(name = "device_id", nullable = false)
    private String deviceId;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "bound_at", nullable = false)
    private OffsetDateTime boundAt = OffsetDateTime.now();

    @Column(name = "unbound_at")
    private OffsetDateTime unboundAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unbound_by_id")
    private User unboundBy;

    public DeviceBinding(Employee employee, String deviceId) {
        this.employee = employee;
        this.deviceId = deviceId;
    }
}
