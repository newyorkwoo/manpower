package com.manpower.locations.entity;

import com.manpower.accounts.entity.User;
import com.manpower.common.entity.EffectiveDateEntity;
import com.manpower.employees.entity.Employee;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "locations_employeelocationpermission")
public class EmployeeLocationPermission extends EffectiveDateEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "location_id", nullable = false)
    private Location location;

    @Column(name = "is_primary", nullable = false)
    private boolean primary = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "permission_source", nullable = false, length = 16)
    private PermissionSource permissionSource;

    @Enumerated(EnumType.STRING)
    @Column(name = "grant_type", nullable = false, length = 8)
    private GrantType grantType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "source_group_permission_id")
    private LocationGroupPermission sourceGroupPermission;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "granted_by_id")
    private User grantedBy;

    @Column(name = "granted_at", nullable = false)
    private OffsetDateTime grantedAt = OffsetDateTime.now();

    public EmployeeLocationPermission(Employee employee, Location location, PermissionSource source, GrantType grantType) {
        this.employee = employee;
        this.location = location;
        this.permissionSource = source;
        this.grantType = grantType;
    }
}
