package com.manpower.locations.service;

import com.manpower.accounts.service.ScopeResolutionService;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.locations.dto.LocationCreateRequest;
import com.manpower.locations.dto.LocationResponse;
import com.manpower.locations.entity.FenceType;
import com.manpower.locations.entity.Location;
import com.manpower.locations.repository.LocationRepository;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LocationService {

    private final LocationRepository locationRepository;
    private final LegalEntityRepository legalEntityRepository;
    private final ScopeResolutionService scopeResolutionService;

    public LocationService(
            LocationRepository locationRepository,
            LegalEntityRepository legalEntityRepository,
            ScopeResolutionService scopeResolutionService) {
        this.locationRepository = locationRepository;
        this.legalEntityRepository = legalEntityRepository;
        this.scopeResolutionService = scopeResolutionService;
    }

    /** Moved out of the DTO/serializer layer so Admin-side callers (Phase F7) can reuse the same check, not just the API. */
    public void validateLocationLegalEntityScope(UUID actorUserId, UUID legalEntityId) {
        var scope = scopeResolutionService.adminLegalEntityScope(actorUserId, LocalDate.now());
        if (!scope.unrestricted() && !scope.legalEntityIds().contains(legalEntityId)) {
            throw new LocationScopeException("Legal entity " + legalEntityId + " is outside your admin scope");
        }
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
        return locationRepository.save(location);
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
                location.isActive());
    }
}
