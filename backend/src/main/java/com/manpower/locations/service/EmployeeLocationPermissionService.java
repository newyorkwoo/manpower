package com.manpower.locations.service;

import com.manpower.common.audit.ActionType;
import com.manpower.common.audit.AuditService;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.locations.dto.EmployeeLocationPermissionRequest;
import com.manpower.locations.dto.EmployeeLocationPermissionResponse;
import com.manpower.locations.entity.EmployeeLocationPermission;
import com.manpower.locations.entity.GrantType;
import com.manpower.locations.entity.Location;
import com.manpower.locations.entity.LocationGroupPermission;
import com.manpower.locations.entity.PermissionSource;
import com.manpower.locations.repository.EmployeeLocationPermissionRepository;
import com.manpower.locations.repository.LocationGroupPermissionRepository;
import com.manpower.locations.repository.LocationRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The API-side write path for EmployeeLocationPermission previously had no audit
 * trail at all while Django Admin did (via AuditedAdminMixin) -- this service closes
 * that gap, matching the Django project's own fix for the same issue.
 */
@Service
public class EmployeeLocationPermissionService {

    private final EmployeeLocationPermissionRepository employeeLocationPermissionRepository;
    private final EmployeeRepository employeeRepository;
    private final LocationRepository locationRepository;
    private final LocationGroupPermissionRepository locationGroupPermissionRepository;
    private final LocationService locationService;
    private final AuditService auditService;

    public EmployeeLocationPermissionService(
            EmployeeLocationPermissionRepository employeeLocationPermissionRepository,
            EmployeeRepository employeeRepository,
            LocationRepository locationRepository,
            LocationGroupPermissionRepository locationGroupPermissionRepository,
            LocationService locationService,
            AuditService auditService) {
        this.employeeLocationPermissionRepository = employeeLocationPermissionRepository;
        this.employeeRepository = employeeRepository;
        this.locationRepository = locationRepository;
        this.locationGroupPermissionRepository = locationGroupPermissionRepository;
        this.locationService = locationService;
        this.auditService = auditService;
    }

    /**
     * Clears the WHOLE authorized-locations cache rather than the one (employee,
     * location) entry this grant affects -- GeofencingService's cache uses Spring's
     * default composite key (employeeId, locationId, asOf), and asOf is "today"
     * evaluated at read time, so there's no fixed key to evict precisely from write-side
     * code. Grants are low-frequency compared to punches, so clearing the whole
     * (small, 20s-TTL) cache on a write is cheap; reconstructing the exact key isn't
     * worth the complexity it would add here.
     */
    @CacheEvict(cacheNames = "authorized-locations", allEntries = true)
    @Transactional
    public EmployeeLocationPermission grant(
            UUID actorUserId, EmployeeLocationPermissionRequest request, HttpServletRequest httpRequest) {
        Employee employee = employeeRepository.findById(request.employeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + request.employeeId()));
        Location location = locationRepository.findById(request.locationId())
                .orElseThrow(() -> new ResourceNotFoundException("Location not found: " + request.locationId()));

        // Scope check runs against the EMPLOYEE's legal entity, not the location's --
        // an admin must be authorized over the person being granted access, mirroring
        // the Django project's validate_employee_location_permission_scope.
        locationService.validateLocationLegalEntityScope(actorUserId, employee.getLegalEntity().getId());

        EmployeeLocationPermission permission =
                new EmployeeLocationPermission(employee, location, request.permissionSource(), request.grantType());
        permission.setPrimary(request.primary());
        if (request.sourceGroupPermissionId() != null) {
            LocationGroupPermission source = locationGroupPermissionRepository.findById(request.sourceGroupPermissionId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Location group permission not found: " + request.sourceGroupPermissionId()));
            permission.setSourceGroupPermission(source);
        }
        permission = employeeLocationPermissionRepository.save(permission);

        auditService.record(
                actorUserId,
                ActionType.LOCATION_PERMISSION_CHANGE,
                "EmployeeLocationPermission",
                permission.getId(),
                null,
                Map.of(
                        "employeeId", employee.getId().toString(),
                        "locationId", location.getId().toString(),
                        "grantType", permission.getGrantType().name(),
                        "permissionSource", permission.getPermissionSource().name()),
                "",
                httpRequest);

        return permission;
    }

    /** "Revoke" never mutates or removes an existing row -- it inserts a new INDIVIDUAL/REVOKE row, which GeofencingService.resolveGrant's precedence rule (latest INDIVIDUAL row always wins) guarantees will override any prior grant, including group-sourced ones, without touching the read path at all. */
    @CacheEvict(cacheNames = "authorized-locations", allEntries = true)
    @Transactional
    public void revoke(UUID actorUserId, UUID permissionId, HttpServletRequest httpRequest) {
        EmployeeLocationPermission existing = employeeLocationPermissionRepository.findById(permissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee location permission not found: " + permissionId));

        locationService.validateLocationLegalEntityScope(actorUserId, existing.getEmployee().getLegalEntity().getId());

        EmployeeLocationPermission override =
                new EmployeeLocationPermission(existing.getEmployee(), existing.getLocation(), PermissionSource.INDIVIDUAL, GrantType.REVOKE);
        override = employeeLocationPermissionRepository.save(override);

        auditService.record(
                actorUserId,
                ActionType.LOCATION_PERMISSION_CHANGE,
                "EmployeeLocationPermission",
                override.getId(),
                Map.of("employeeId", existing.getEmployee().getId().toString(), "locationId", existing.getLocation().getId().toString()),
                Map.of("grantType", "REVOKE", "permissionSource", "INDIVIDUAL"),
                "revoked",
                httpRequest);
    }

    @Transactional(readOnly = true)
    public List<EmployeeLocationPermissionResponse> listForLocation(UUID locationId) {
        return employeeLocationPermissionRepository.findByLocationIdOrderByGrantedAtDesc(locationId).stream()
                .map(this::toResponse)
                .toList();
    }

    private EmployeeLocationPermissionResponse toResponse(EmployeeLocationPermission permission) {
        return new EmployeeLocationPermissionResponse(
                permission.getId(),
                permission.getEmployee().getId(),
                permission.getEmployee().getEmployeeNo(),
                permission.getEmployee().getName(),
                permission.getLocation().getId(),
                permission.isPrimary(),
                permission.getPermissionSource(),
                permission.getGrantType(),
                permission.getSourceGroupPermission() == null ? null : permission.getSourceGroupPermission().getId(),
                permission.getGrantedBy() == null ? null : permission.getGrantedBy().getEmployeeNo(),
                permission.getGrantedAt(),
                permission.getEffectiveFrom(),
                permission.getEffectiveTo());
    }
}
