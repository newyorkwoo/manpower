package com.manpower.locations.web;

import com.manpower.accounts.security.CurrentUserService;
import com.manpower.accounts.security.RoleGuard;
import com.manpower.locations.dto.EmployeeLocationPermissionRequest;
import com.manpower.locations.dto.EmployeeLocationPermissionResponse;
import com.manpower.locations.entity.EmployeeLocationPermission;
import com.manpower.locations.service.EmployeeLocationPermissionService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/employee-location-permissions")
public class EmployeeLocationPermissionController {

    private final EmployeeLocationPermissionService employeeLocationPermissionService;
    private final RoleGuard roleGuard;
    private final CurrentUserService currentUserService;

    public EmployeeLocationPermissionController(
            EmployeeLocationPermissionService employeeLocationPermissionService,
            RoleGuard roleGuard,
            CurrentUserService currentUserService) {
        this.employeeLocationPermissionService = employeeLocationPermissionService;
        this.roleGuard = roleGuard;
        this.currentUserService = currentUserService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public UUID create(@Valid @RequestBody EmployeeLocationPermissionRequest request, HttpServletRequest httpRequest) {
        roleGuard.requireAdmin();
        EmployeeLocationPermission permission = employeeLocationPermissionService.grant(
                currentUserService.requireCurrentUserId(), request, httpRequest);
        return permission.getId();
    }

    @GetMapping("/by-location/{locationId}")
    public List<EmployeeLocationPermissionResponse> listForLocation(@PathVariable UUID locationId) {
        roleGuard.requireAdmin();
        return employeeLocationPermissionService.listForLocation(locationId);
    }

    @PostMapping("/{id}/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable UUID id, HttpServletRequest httpRequest) {
        roleGuard.requireAdmin();
        employeeLocationPermissionService.revoke(currentUserService.requireCurrentUserId(), id, httpRequest);
    }
}
