package com.manpower.locations.service;

import com.manpower.accounts.service.ScopeResolutionService;
import com.manpower.accounts.service.ScopeResolutionService.AdminLegalEntityScope;
import com.manpower.common.audit.ActionType;
import com.manpower.common.audit.AuditService;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.locations.dto.LocationCreateRequest;
import com.manpower.locations.dto.LocationResponse;
import com.manpower.locations.dto.LocationUpdateRequest;
import com.manpower.locations.entity.FenceType;
import com.manpower.locations.entity.Location;
import com.manpower.locations.repository.LocationRepository;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.LegalEntityRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LocationService {

    private final LocationRepository locationRepository;
    private final LegalEntityRepository legalEntityRepository;
    private final ScopeResolutionService scopeResolutionService;
    private final AuditService auditService;

    public LocationService(
            LocationRepository locationRepository,
            LegalEntityRepository legalEntityRepository,
            ScopeResolutionService scopeResolutionService,
            AuditService auditService) {
        this.locationRepository = locationRepository;
        this.legalEntityRepository = legalEntityRepository;
        this.scopeResolutionService = scopeResolutionService;
        this.auditService = auditService;
    }

    /** Moved out of the DTO/serializer layer so Admin-side callers (Phase F7) can reuse the same check, not just the API. */
    public void validateLocationLegalEntityScope(UUID actorUserId, UUID legalEntityId) {
        assertInScope(scopeResolutionService.adminLegalEntityScope(actorUserId, LocalDate.now()), legalEntityId);
    }

    private static void assertInScope(AdminLegalEntityScope scope, UUID legalEntityId) {
        if (!scope.unrestricted() && !scope.legalEntityIds().contains(legalEntityId)) {
            throw new LocationScopeException("Legal entity " + legalEntityId + " is outside your admin scope");
        }
    }

    /**
     * A LEGAL_ENTITY-scoped admin only sees locations within their own scope here --
     * mirrors the write-side {@link #validateLocationLegalEntityScope} check instead of
     * the unscoped {@code locationRepository.findAll()} this used to be, which let a
     * scoped admin read every legal entity's locations even though create/update/
     * deactivate all correctly reject anything outside their scope.
     */
    public Page<Location> list(UUID actorUserId, Pageable pageable) {
        var scope = scopeResolutionService.adminLegalEntityScope(actorUserId, LocalDate.now());
        return scope.unrestricted()
                ? locationRepository.findAll(pageable)
                : locationRepository.findByLegalEntity_IdIn(scope.legalEntityIds(), pageable);
    }

    @Transactional
    public Location create(UUID actorUserId, LocationCreateRequest request) {
        validateLocationLegalEntityScope(actorUserId, request.legalEntityId());

        LegalEntity legalEntity = legalEntityRepository.findById(request.legalEntityId())
                .orElseThrow(() -> new ResourceNotFoundException("Legal entity not found: " + request.legalEntityId()));

        Location location = request.fenceType() == FenceType.CIRCLE
                ? Location.circleFence(
                        legalEntity, request.code(), request.name(), request.point(), request.fenceRadiusMeters())
                : Location.polygonFence(legalEntity, request.code(), request.name(), request.point(), request.fencePolygon());
        location.setAddress(request.address() == null ? "" : request.address());
        location.setAuxVerificationRequired(Boolean.TRUE.equals(request.auxVerificationRequired()));
        location.setNfcTagId(request.nfcTagId());
        location.setQrCodeEnabled(Boolean.TRUE.equals(request.qrCodeEnabled()));
        location = locationRepository.save(location);

        auditService.record(
                actorUserId, ActionType.LOCATION_CHANGE, "Location", location.getId(),
                null, Map.of("code", location.getCode(), "name", location.getName()), "", null);

        return location;
    }

    /** Cache keyed by (employeeId, locationId, asOf) has no fixed key to evict precisely from here -- see EmployeeLocationPermissionService.grant's javadoc for the same tradeoff. */
    @CacheEvict(cacheNames = "authorized-locations", allEntries = true)
    @Transactional
    public Location update(UUID actorUserId, UUID locationId, LocationUpdateRequest request) {
        AdminLegalEntityScope scope = scopeResolutionService.adminLegalEntityScope(actorUserId, LocalDate.now());
        // Checked before loading the row (same as create()) so an out-of-scope target
        // legal entity is rejected without ever confirming whether locationId exists.
        assertInScope(scope, request.legalEntityId());

        Location location = locationRepository.findById(locationId)
                .orElseThrow(() -> new ResourceNotFoundException("Location not found: " + locationId));
        // Also check the location's CURRENT legal entity, not just the requested target --
        // a LEGAL_ENTITY-scoped admin must not be able to reach into another legal
        // entity's location just because the request's destination entity is inside
        // their own scope (was: only the target was checked, letting a scoped admin
        // repoint any location system-wide into their own entity). This one is
        // necessarily checked after the load, since the current entity isn't known
        // until the row is read.
        assertInScope(scope, location.getLegalEntity().getId());

        LegalEntity legalEntity = legalEntityRepository.findById(request.legalEntityId())
                .orElseThrow(() -> new ResourceNotFoundException("Legal entity not found: " + request.legalEntityId()));

        Map<String, Object> before = Map.of(
                "name", location.getName(), "active", location.isActive(), "fenceType", location.getFenceType().name());

        location.setLegalEntity(legalEntity);
        location.setCode(request.code());
        location.setName(request.name());
        location.setAddress(request.address() == null ? "" : request.address());
        location.setPoint(request.point());
        location.setFenceType(request.fenceType());
        location.setFenceRadiusMeters(request.fenceType() == FenceType.CIRCLE ? request.fenceRadiusMeters() : null);
        location.setFencePolygon(request.fenceType() == FenceType.POLYGON ? request.fencePolygon() : null);
        location.setAuxVerificationRequired(Boolean.TRUE.equals(request.auxVerificationRequired()));
        location.setNfcTagId(request.nfcTagId());
        location.setQrCodeEnabled(Boolean.TRUE.equals(request.qrCodeEnabled()));
        location.setActive(!Boolean.FALSE.equals(request.active()));

        auditService.record(
                actorUserId, ActionType.LOCATION_CHANGE, "Location", location.getId(),
                before,
                Map.of("name", location.getName(), "active", location.isActive(), "fenceType", location.getFenceType().name()),
                "", null);

        return location;
    }

    /** Soft-delete only -- GeofencingService.authorizedLocations already filters on Location::isActive, and hard-deleting would orphan historical PunchRecord/EmployeeLocationPermission rows that reference this location. */
    @CacheEvict(cacheNames = "authorized-locations", allEntries = true)
    @Transactional
    public void deactivate(UUID actorUserId, UUID locationId, HttpServletRequest httpRequest) {
        Location location = locationRepository.findById(locationId)
                .orElseThrow(() -> new ResourceNotFoundException("Location not found: " + locationId));
        validateLocationLegalEntityScope(actorUserId, location.getLegalEntity().getId());

        location.setActive(false);

        auditService.record(
                actorUserId, ActionType.LOCATION_CHANGE, "Location", location.getId(),
                Map.of("active", true), Map.of("active", false), "deactivated", httpRequest);
    }

    public LocationResponse toResponse(Location location) {
        return new LocationResponse(
                location.getId(),
                location.getCode(),
                location.getName(),
                location.getAddress(),
                location.getLegalEntity().getId(),
                location.getPoint(),
                location.getFenceType(),
                location.getFenceRadiusMeters(),
                location.getFencePolygon(),
                location.isAuxVerificationRequired(),
                location.getNfcTagId(),
                location.isQrCodeEnabled(),
                location.isActive());
    }
}
