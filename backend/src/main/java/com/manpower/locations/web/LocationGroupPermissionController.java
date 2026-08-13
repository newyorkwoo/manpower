package com.manpower.locations.web;

import com.manpower.accounts.security.CurrentUserService;
import com.manpower.accounts.security.RoleGuard;
import com.manpower.locations.dto.LocationGroupPermissionRequest;
import com.manpower.locations.dto.LocationGroupPermissionResponse;
import com.manpower.locations.entity.LocationGroupPermission;
import com.manpower.locations.service.LocationGroupPermissionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/location-group-permissions")
public class LocationGroupPermissionController {

    private final LocationGroupPermissionService locationGroupPermissionService;
    private final RoleGuard roleGuard;
    private final CurrentUserService currentUserService;

    public LocationGroupPermissionController(
            LocationGroupPermissionService locationGroupPermissionService,
            RoleGuard roleGuard,
            CurrentUserService currentUserService) {
        this.locationGroupPermissionService = locationGroupPermissionService;
        this.roleGuard = roleGuard;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public List<LocationGroupPermissionResponse> listForLocation(@RequestParam UUID locationId) {
        roleGuard.requireAdmin();
        return locationGroupPermissionService.listForLocation(locationId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UUID grant(@Valid @RequestBody LocationGroupPermissionRequest request, HttpServletRequest httpRequest) {
        roleGuard.requireAdmin();
        LocationGroupPermission granted =
                locationGroupPermissionService.grant(currentUserService.requireCurrentUserId(), request, httpRequest);
        return granted.getId();
    }

    @PostMapping("/{id}/resync")
    public Map<String, Integer> resync(@PathVariable UUID id, HttpServletRequest httpRequest) {
        roleGuard.requireAdmin();
        int newlyAdded = locationGroupPermissionService.resync(currentUserService.requireCurrentUserId(), id, httpRequest);
        return Map.of("newlyAddedCount", newlyAdded);
    }

    @PostMapping("/{id}/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable UUID id, HttpServletRequest httpRequest) {
        roleGuard.requireAdmin();
        locationGroupPermissionService.revoke(currentUserService.requireCurrentUserId(), id, httpRequest);
    }
}
