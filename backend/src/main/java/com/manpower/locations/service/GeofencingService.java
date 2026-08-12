package com.manpower.locations.service;

import com.manpower.locations.entity.EmployeeLocationPermission;
import com.manpower.locations.entity.FenceType;
import com.manpower.locations.entity.GrantType;
import com.manpower.locations.entity.Location;
import com.manpower.locations.entity.PermissionSource;
import com.manpower.locations.repository.EmployeeLocationPermissionRepository;
import com.manpower.locations.repository.LocationRepository;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.locationtech.jts.geom.Point;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Single source of truth for "is this employee authorized at this location, right
 * now" -- mirrors the Django project's geofencing.py exactly, including the precedence
 * rule: an active INDIVIDUAL-source permission wins outright (REVOKE overrides a group
 * grant, GRANT permits even without one); with no individual record, fall back to
 * whether any active DEPARTMENT/JOB_GROUP-source GRANT exists. Both entry points
 * (single-location hasActiveLocationPermission, multi-location authorizedLocations)
 * apply this same precedence via one private method, so they can never drift apart --
 * the Django project explicitly called out that having two independent
 * implementations of this rule was a real bug risk it wanted to eliminate.
 */
@Service
public class GeofencingService {

    private final LocationRepository locationRepository;
    private final EmployeeLocationPermissionRepository employeeLocationPermissionRepository;

    public GeofencingService(
            LocationRepository locationRepository,
            EmployeeLocationPermissionRepository employeeLocationPermissionRepository) {
        this.locationRepository = locationRepository;
        this.employeeLocationPermissionRepository = employeeLocationPermissionRepository;
    }

    public boolean isPointWithinFence(Location location, Point point) {
        if (location.getFenceType() == FenceType.CIRCLE) {
            return locationRepository.isWithinCircleFence(location.getId(), point, location.getFenceRadiusMeters());
        }
        return locationRepository.isWithinPolygonFence(location.getId(), point);
    }

    /**
     * Narrow, single-location check -- the punch hot path's authorization query.
     * Cached with a short TTL (application.yml: 20s) rather than left uncached: this
     * near-static data was being recomputed from Postgres on every single punch in the
     * Django project. Deliberate tradeoff -- see the class javadoc on
     * {@code EmployeeLocationPermissionService.grant} for the eviction side of this.
     * Across horizontally-scaled replicas, a permission change is visible immediately
     * on the replica that made it and within the TTL window on the others; this
     * eventual-consistency gap is accepted deliberately, not an oversight.
     */
    @Cacheable(cacheNames = "authorized-locations")
    public boolean hasActiveLocationPermission(UUID employeeId, UUID locationId, LocalDate asOf) {
        List<EmployeeLocationPermission> permissions =
                employeeLocationPermissionRepository.findActiveForEmployeeAndLocation(employeeId, locationId, asOf);
        return resolveGrant(permissions);
    }

    /** Broader query backing the self-service "which locations can I punch at" list. */
    @Transactional(readOnly = true)
    public List<Location> authorizedLocations(UUID employeeId, LocalDate asOf) {
        List<EmployeeLocationPermission> permissions =
                employeeLocationPermissionRepository.findActiveForEmployee(employeeId, asOf);

        Map<UUID, List<EmployeeLocationPermission>> byLocation = permissions.stream()
                .collect(Collectors.groupingBy(p -> p.getLocation().getId()));

        return byLocation.values().stream()
                .filter(this::resolveGrant)
                .map(list -> list.get(0).getLocation())
                .filter(Location::isActive)
                .toList();
    }

    private boolean resolveGrant(List<EmployeeLocationPermission> permissionsForOneLocation) {
        var individual = permissionsForOneLocation.stream()
                .filter(p -> p.getPermissionSource() == PermissionSource.INDIVIDUAL)
                .max(Comparator.comparing(EmployeeLocationPermission::getGrantedAt));
        if (individual.isPresent()) {
            return individual.get().getGrantType() == GrantType.GRANT;
        }
        return permissionsForOneLocation.stream().anyMatch(p ->
                p.getGrantType() == GrantType.GRANT
                        && (p.getPermissionSource() == PermissionSource.DEPARTMENT
                                || p.getPermissionSource() == PermissionSource.JOB_GROUP));
    }

    public record PunchEligibility(boolean isAuthorizedLocation, boolean isWithinFence) {
        public boolean isValidPunch() {
            return isAuthorizedLocation && isWithinFence;
        }
    }

    /**
     * Returns both flags without deciding pass/fail -- an unauthorized location or
     * out-of-fence punch is NOT rejected here; the attendance module (Phase B4) marks
     * it as an anomaly and still records it, per the Labor Standards Act §30
     * record-keeping duty.
     */
    public PunchEligibility checkPunchEligibility(UUID employeeId, Location location, Point point, LocalDate asOf) {
        return new PunchEligibility(
                hasActiveLocationPermission(employeeId, location.getId(), asOf),
                isPointWithinFence(location, point));
    }
}
