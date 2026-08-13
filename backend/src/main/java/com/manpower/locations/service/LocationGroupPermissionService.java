package com.manpower.locations.service;

import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.common.audit.ActionType;
import com.manpower.common.audit.AuditService;
import com.manpower.common.exception.DomainValidationException;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.locations.dto.LocationGroupPermissionRequest;
import com.manpower.locations.dto.LocationGroupPermissionResponse;
import com.manpower.locations.entity.EmployeeLocationPermission;
import com.manpower.locations.entity.GrantType;
import com.manpower.locations.entity.Location;
import com.manpower.locations.entity.LocationGroupPermission;
import com.manpower.locations.entity.PermissionSource;
import com.manpower.locations.repository.EmployeeLocationPermissionRepository;
import com.manpower.locations.repository.LocationGroupPermissionRepository;
import com.manpower.locations.repository.LocationRepository;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.JobGroup;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.JobGroupRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the fan-out mechanism {@link LocationGroupPermission}'s own javadoc describes
 * but that never got implemented in either the Django project or this port: granting a
 * department/job-group access to a location materializes one {@link EmployeeLocationPermission}
 * row per CURRENT member at grant time (permissionSource DEPARTMENT/JOB_GROUP, tagged
 * back via sourceGroupPermission). Deliberately not auto-synced on department/job-group
 * membership change (see the entity javadoc's own reasoning) -- {@link #resync} is the
 * explicit, admin-triggered catch-up action for employees who joined afterward. None of
 * this touches {@link GeofencingService}, which keeps reading only EmployeeLocationPermission
 * exactly as it does today, including on the punch hot path.
 */
@Service
public class LocationGroupPermissionService {

    private final LocationGroupPermissionRepository locationGroupPermissionRepository;
    private final EmployeeLocationPermissionRepository employeeLocationPermissionRepository;
    private final LocationRepository locationRepository;
    private final DepartmentRepository departmentRepository;
    private final JobGroupRepository jobGroupRepository;
    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final LocationService locationService;
    private final AuditService auditService;

    public LocationGroupPermissionService(
            LocationGroupPermissionRepository locationGroupPermissionRepository,
            EmployeeLocationPermissionRepository employeeLocationPermissionRepository,
            LocationRepository locationRepository,
            DepartmentRepository departmentRepository,
            JobGroupRepository jobGroupRepository,
            EmployeeRepository employeeRepository,
            UserRepository userRepository,
            LocationService locationService,
            AuditService auditService) {
        this.locationGroupPermissionRepository = locationGroupPermissionRepository;
        this.employeeLocationPermissionRepository = employeeLocationPermissionRepository;
        this.locationRepository = locationRepository;
        this.departmentRepository = departmentRepository;
        this.jobGroupRepository = jobGroupRepository;
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.locationService = locationService;
        this.auditService = auditService;
    }

    @CacheEvict(cacheNames = "authorized-locations", allEntries = true)
    @Transactional
    public LocationGroupPermission grant(UUID actorUserId, LocationGroupPermissionRequest request, HttpServletRequest httpRequest) {
        boolean hasDepartment = request.departmentId() != null;
        boolean hasJobGroup = request.jobGroupId() != null;
        if (hasDepartment == hasJobGroup) {
            throw new DomainValidationException("Exactly one of departmentId/jobGroupId must be set");
        }

        Location location = locationRepository.findById(request.locationId())
                .orElseThrow(() -> new ResourceNotFoundException("Location not found: " + request.locationId()));
        locationService.validateLocationLegalEntityScope(actorUserId, location.getLegalEntity().getId());
        User actor = userRepository.findById(actorUserId).orElse(null);

        LocationGroupPermission groupPermission;
        List<Employee> members;
        PermissionSource source;
        if (hasDepartment) {
            Department department = departmentRepository.findById(request.departmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + request.departmentId()));
            groupPermission = LocationGroupPermission.forDepartment(location, department);
            members = employeeRepository.findByDepartmentIdAndActiveTrue(department.getId());
            source = PermissionSource.DEPARTMENT;
        } else {
            JobGroup jobGroup = jobGroupRepository.findById(request.jobGroupId())
                    .orElseThrow(() -> new ResourceNotFoundException("Job group not found: " + request.jobGroupId()));
            groupPermission = LocationGroupPermission.forJobGroup(location, jobGroup);
            members = employeeRepository.findByJobGroupIdAndActiveTrue(jobGroup.getId());
            source = PermissionSource.JOB_GROUP;
        }
        groupPermission.setGrantedBy(actor);
        groupPermission = locationGroupPermissionRepository.save(groupPermission);

        fanOutTo(members, location, source, groupPermission, actor);

        auditService.record(
                actorUserId, ActionType.LOCATION_PERMISSION_CHANGE, "LocationGroupPermission", groupPermission.getId(),
                null,
                Map.of("locationId", location.getId().toString(), "permissionSource", source.name(), "memberCount", members.size()),
                "", httpRequest);

        return groupPermission;
    }

    /** Only creates rows for members who joined the department/job-group after the original grant (or resync) -- existing fan-out rows are left untouched. */
    @CacheEvict(cacheNames = "authorized-locations", allEntries = true)
    @Transactional
    public int resync(UUID actorUserId, UUID groupPermissionId, HttpServletRequest httpRequest) {
        LocationGroupPermission groupPermission = locationGroupPermissionRepository.findById(groupPermissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Location group permission not found: " + groupPermissionId));
        locationService.validateLocationLegalEntityScope(actorUserId, groupPermission.getLocation().getLegalEntity().getId());

        boolean isDepartment = groupPermission.getDepartment() != null;
        List<Employee> currentMembers = isDepartment
                ? employeeRepository.findByDepartmentIdAndActiveTrue(groupPermission.getDepartment().getId())
                : employeeRepository.findByJobGroupIdAndActiveTrue(groupPermission.getJobGroup().getId());

        Set<UUID> alreadyFannedOut = employeeLocationPermissionRepository.findBySourceGroupPermissionId(groupPermissionId).stream()
                .map(p -> p.getEmployee().getId())
                .collect(Collectors.toSet());
        List<Employee> newMembers = currentMembers.stream().filter(e -> !alreadyFannedOut.contains(e.getId())).toList();

        User actor = userRepository.findById(actorUserId).orElse(null);
        PermissionSource source = isDepartment ? PermissionSource.DEPARTMENT : PermissionSource.JOB_GROUP;
        fanOutTo(newMembers, groupPermission.getLocation(), source, groupPermission, actor);

        auditService.record(
                actorUserId, ActionType.LOCATION_PERMISSION_CHANGE, "LocationGroupPermission", groupPermission.getId(),
                null, Map.of("newlyAddedCount", newMembers.size()), "resynced", httpRequest);

        return newMembers.size();
    }

    /**
     * Expires the group grant itself and every still-active row it fanned out --
     * individual overrides created since then (via EmployeeLocationPermissionService.revoke
     * or a later manual grant) are untouched, since they're never sourceGroupPermission-tagged
     * to this row. effectiveTo is set to TODAY, matching RoleAssignmentService.revoke's
     * existing convention across this codebase: EffectiveDateEntity.isActiveAsOf treats
     * effectiveTo as inclusive of that whole day, so the row (and therefore the member's
     * access) stays active through the end of today and is only excluded starting tomorrow.
     * A same-day cutoff isn't representable here at all -- the DB CHECK constraint
     * (effective_to >= effective_from) rejects anything earlier than the grant's own
     * effectiveFrom, which for a same-day grant+revoke is today.
     */
    @CacheEvict(cacheNames = "authorized-locations", allEntries = true)
    @Transactional
    public void revoke(UUID actorUserId, UUID groupPermissionId, HttpServletRequest httpRequest) {
        LocationGroupPermission groupPermission = locationGroupPermissionRepository.findById(groupPermissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Location group permission not found: " + groupPermissionId));
        locationService.validateLocationLegalEntityScope(actorUserId, groupPermission.getLocation().getLegalEntity().getId());

        LocalDate today = LocalDate.now();
        groupPermission.setEffectiveTo(today);

        int revokedCount = 0;
        for (EmployeeLocationPermission fannedOut : employeeLocationPermissionRepository.findBySourceGroupPermissionId(groupPermissionId)) {
            if (fannedOut.getEffectiveTo() == null) {
                fannedOut.setEffectiveTo(today);
                revokedCount++;
            }
        }

        auditService.record(
                actorUserId, ActionType.LOCATION_PERMISSION_CHANGE, "LocationGroupPermission", groupPermission.getId(),
                Map.of("effectiveTo", "null"), Map.of("effectiveTo", today.toString(), "revokedMemberCount", revokedCount),
                "revoked", httpRequest);
    }

    @Transactional(readOnly = true)
    public List<LocationGroupPermissionResponse> listForLocation(UUID locationId) {
        return locationGroupPermissionRepository.findByLocationIdOrderByGrantedAtDesc(locationId).stream()
                .map(this::toResponse)
                .toList();
    }

    private void fanOutTo(List<Employee> members, Location location, PermissionSource source, LocationGroupPermission groupPermission, User actor) {
        for (Employee member : members) {
            EmployeeLocationPermission permission = new EmployeeLocationPermission(member, location, source, GrantType.GRANT);
            permission.setSourceGroupPermission(groupPermission);
            permission.setGrantedBy(actor);
            employeeLocationPermissionRepository.save(permission);
        }
    }

    private LocationGroupPermissionResponse toResponse(LocationGroupPermission groupPermission) {
        int memberCount = (int) employeeLocationPermissionRepository.findBySourceGroupPermissionId(groupPermission.getId()).stream()
                .filter(p -> p.getEffectiveTo() == null)
                .count();
        return new LocationGroupPermissionResponse(
                groupPermission.getId(),
                groupPermission.getLocation().getId(),
                groupPermission.getDepartment() == null ? null : groupPermission.getDepartment().getId(),
                groupPermission.getDepartment() == null ? null : groupPermission.getDepartment().getName(),
                groupPermission.getJobGroup() == null ? null : groupPermission.getJobGroup().getId(),
                groupPermission.getJobGroup() == null ? null : groupPermission.getJobGroup().getName(),
                groupPermission.getGrantedBy() == null ? null : groupPermission.getGrantedBy().getEmployeeNo(),
                groupPermission.getGrantedAt(),
                groupPermission.getEffectiveFrom(),
                groupPermission.getEffectiveTo(),
                memberCount);
    }
}
