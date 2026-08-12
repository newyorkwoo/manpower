package com.manpower.locations.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.manpower.AbstractIntegrationTest;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.service.EmployeeService;
import com.manpower.locations.entity.EmployeeLocationPermission;
import com.manpower.locations.entity.GrantType;
import com.manpower.locations.entity.Location;
import com.manpower.locations.entity.PermissionSource;
import com.manpower.locations.geo.GeoPoints;
import com.manpower.locations.repository.EmployeeLocationPermissionRepository;
import com.manpower.locations.repository.LocationRepository;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Point;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class GeofencingServiceTest extends AbstractIntegrationTest {

    // Taipei 101 vicinity -- arbitrary real-world coordinates for the fence math.
    private static final Point CENTER = GeoPoints.of(121.5645, 25.0330);
    private static final Point NEARBY = GeoPoints.of(121.5646, 25.0331); // within ~100m
    private static final Point FAR_AWAY = GeoPoints.of(121.6000, 25.0800); // several km away

    @Autowired
    private GeofencingService geofencingService;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private EmployeeLocationPermissionRepository employeeLocationPermissionRepository;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;

    @Test
    void circleFenceAcceptsANearbyPointAndRejectsAFarOne() {
        Location location = locationRepository.save(
                Location.circleFence(legalEntity(), "GEO-CIRCLE", "Circle Site", CENTER, 100));

        assertThat(geofencingService.isPointWithinFence(location, NEARBY)).isTrue();
        assertThat(geofencingService.isPointWithinFence(location, FAR_AWAY)).isFalse();
    }

    @Test
    void individualRevokeOverridesAnActiveDepartmentGrant() {
        Employee employee = employee();
        Location location = locationRepository.save(
                Location.circleFence(legalEntity(), "GEO-REVOKE", "Revoke Site", CENTER, 100));
        grant(employee, location, PermissionSource.DEPARTMENT, GrantType.GRANT);
        grant(employee, location, PermissionSource.INDIVIDUAL, GrantType.REVOKE);

        assertThat(geofencingService.hasActiveLocationPermission(employee.getId(), location.getId(), LocalDate.now()))
                .isFalse();
    }

    @Test
    void individualGrantWorksEvenWithoutAnyGroupGrant() {
        Employee employee = employee();
        Location location = locationRepository.save(
                Location.circleFence(legalEntity(), "GEO-IND-GRANT", "Individual Grant Site", CENTER, 100));
        grant(employee, location, PermissionSource.INDIVIDUAL, GrantType.GRANT);

        assertThat(geofencingService.hasActiveLocationPermission(employee.getId(), location.getId(), LocalDate.now()))
                .isTrue();
    }

    @Test
    void departmentGrantAppliesWhenNoIndividualOverrideExists() {
        Employee employee = employee();
        Location location = locationRepository.save(
                Location.circleFence(legalEntity(), "GEO-DEPT-GRANT", "Dept Grant Site", CENTER, 100));
        grant(employee, location, PermissionSource.DEPARTMENT, GrantType.GRANT);

        assertThat(geofencingService.hasActiveLocationPermission(employee.getId(), location.getId(), LocalDate.now()))
                .isTrue();
    }

    @Test
    void noPermissionRowsAtAllMeansNotAuthorized() {
        Employee employee = employee();
        Location location = locationRepository.save(
                Location.circleFence(legalEntity(), "GEO-NONE", "No Grant Site", CENTER, 100));

        assertThat(geofencingService.hasActiveLocationPermission(employee.getId(), location.getId(), LocalDate.now()))
                .isFalse();
    }

    @Test
    void authorizedLocationsAppliesTheSamePrecedenceAcrossMultipleLocations() {
        Employee employee = employee();
        Location granted = locationRepository.save(
                Location.circleFence(legalEntity(), "GEO-MULTI-GRANT", "Granted Site", CENTER, 100));
        Location revoked = locationRepository.save(
                Location.circleFence(legalEntity(), "GEO-MULTI-REVOKE", "Revoked Site", CENTER, 100));
        grant(employee, granted, PermissionSource.DEPARTMENT, GrantType.GRANT);
        grant(employee, revoked, PermissionSource.DEPARTMENT, GrantType.GRANT);
        grant(employee, revoked, PermissionSource.INDIVIDUAL, GrantType.REVOKE);

        var authorized = geofencingService.authorizedLocations(employee.getId(), LocalDate.now());

        assertThat(authorized).extracting(Location::getCode).contains("GEO-MULTI-GRANT");
        assertThat(authorized).extracting(Location::getCode).doesNotContain("GEO-MULTI-REVOKE");
    }

    private void grant(Employee employee, Location location, PermissionSource source, GrantType grantType) {
        employeeLocationPermissionRepository.save(new EmployeeLocationPermission(employee, location, source, grantType));
    }

    private LegalEntity legalEntity() {
        return legalEntityRepository.save(new LegalEntity("GEO-LE-" + System.nanoTime() % 100000, "Geo Co", "12345678"));
    }

    private Employee employee() {
        LegalEntity le = legalEntity();
        Department dept = departmentRepository.save(new Department(le, "GEO-D-" + System.nanoTime() % 100000, "Dept"));
        return employeeService.create(new EmployeeCreateRequest(
                "GEO-E-" + System.nanoTime(), "Test Employee", "A" + (100000000 + (System.nanoTime() % 900000000)),
                le.getId(), dept.getId(), null, null, LocalDate.of(2020, 1, 1)));
    }
}
