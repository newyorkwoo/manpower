package com.manpower.locations.web;

import com.manpower.accounts.security.CurrentUserService;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.locations.dto.LocationResponse;
import com.manpower.locations.service.GeofencingService;
import com.manpower.locations.service.LocationService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Self-service, not admin-restricted -- mirrors the Django project's MyLocationsView. */
@RestController
@RequestMapping("/api/my-locations")
public class MyLocationsController {

    private final EmployeeRepository employeeRepository;
    private final GeofencingService geofencingService;
    private final LocationService locationService;
    private final CurrentUserService currentUserService;

    public MyLocationsController(
            EmployeeRepository employeeRepository,
            GeofencingService geofencingService,
            LocationService locationService,
            CurrentUserService currentUserService) {
        this.employeeRepository = employeeRepository;
        this.geofencingService = geofencingService;
        this.locationService = locationService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public List<LocationResponse> list() {
        var employee = employeeRepository.findByUserId(currentUserService.requireCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("No employee record linked to this account"));
        return geofencingService.authorizedLocations(employee.getId(), LocalDate.now()).stream()
                .map(locationService::toResponse)
                .toList();
    }
}
