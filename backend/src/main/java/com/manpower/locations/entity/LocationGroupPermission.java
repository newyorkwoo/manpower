package com.manpower.locations.entity;

import com.manpower.accounts.entity.User;
import com.manpower.common.entity.EffectiveDateEntity;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.JobGroup;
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
 * Record of a system administrator's group-level grant decision (department/job-group
 * -> location). Deliberately NOT auto-expanded into per-employee
 * EmployeeLocationPermission rows on write or on department/job-group membership
 * change -- the Django project's own model docstring calls out that an earlier
 * "expand on change" design was documented but never implemented (dead documentation),
 * and this port doesn't reintroduce it either: tracking department/job-group drift to
 * keep a materialized expansion in sync isn't worth the complexity at this scale.
 * {@code GeofencingService.authorizedLocations}/{@code hasActiveLocationPermission}
 * read ONLY from EmployeeLocationPermission, never from this table -- an admin action
 * that grants group access must create the individual EmployeeLocationPermission rows
 * directly (optionally tagging {@code sourceGroupPermission} back to a row here for
 * traceability of *why* the grant exists, which is this entity's actual purpose).
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "locations_locationgrouppermission")
public class LocationGroupPermission extends EffectiveDateEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "location_id", nullable = false)
    private Location location;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private Department department;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_group_id")
    private JobGroup jobGroup;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "granted_by_id")
    private User grantedBy;

    @Column(name = "granted_at", nullable = false)
    private OffsetDateTime grantedAt = OffsetDateTime.now();

    private LocationGroupPermission(Location location, Department department, JobGroup jobGroup) {
        this.location = location;
        this.department = department;
        this.jobGroup = jobGroup;
    }

    public static LocationGroupPermission forDepartment(Location location, Department department) {
        return new LocationGroupPermission(location, department, null);
    }

    public static LocationGroupPermission forJobGroup(Location location, JobGroup jobGroup) {
        return new LocationGroupPermission(location, null, jobGroup);
    }
}
