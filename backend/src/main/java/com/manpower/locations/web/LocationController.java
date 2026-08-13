package com.manpower.locations.web;

import com.manpower.accounts.security.CurrentUserService;
import com.manpower.accounts.security.RoleGuard;
import com.manpower.locations.dto.LocationCreateRequest;
import com.manpower.locations.dto.LocationResponse;
import com.manpower.locations.dto.LocationUpdateRequest;
import com.manpower.locations.repository.LocationRepository;
import com.manpower.locations.service.LocationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/locations")
public class LocationController {

    private final LocationRepository locationRepository;
    private final LocationService locationService;
    private final RoleGuard roleGuard;
    private final CurrentUserService currentUserService;

    public LocationController(
            LocationRepository locationRepository,
            LocationService locationService,
            RoleGuard roleGuard,
            CurrentUserService currentUserService) {
        this.locationRepository = locationRepository;
        this.locationService = locationService;
        this.roleGuard = roleGuard;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public Page<LocationResponse> list(Pageable pageable) {
        roleGuard.requireAdmin();
        return locationRepository.findAll(pageable).map(locationService::toResponse);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LocationResponse create(@Valid @RequestBody LocationCreateRequest request) {
        roleGuard.requireAdmin();
        return locationService.toResponse(locationService.create(currentUserService.requireCurrentUserId(), request));
    }

    @PutMapping("/{id}")
    public LocationResponse update(@PathVariable UUID id, @Valid @RequestBody LocationUpdateRequest request) {
        roleGuard.requireAdmin();
        return locationService.toResponse(locationService.update(currentUserService.requireCurrentUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deactivate(@PathVariable UUID id, HttpServletRequest httpRequest) {
        roleGuard.requireAdmin();
        locationService.deactivate(currentUserService.requireCurrentUserId(), id, httpRequest);
    }
}
