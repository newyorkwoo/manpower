package com.manpower.leave.entity;

import com.manpower.common.entity.TimestampedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "leave_leavetype")
public class LeaveType extends TimestampedEntity {

    @Column(nullable = false, unique = true, length = 32)
    private String code;

    @Column(nullable = false)
    private String name;

    @Column(name = "is_paid", nullable = false)
    private boolean paid = true;

    @Column(name = "requires_approval", nullable = false)
    private boolean requiresApproval = true;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    public LeaveType(String code, String name) {
        this.code = code;
        this.name = name;
    }
}
