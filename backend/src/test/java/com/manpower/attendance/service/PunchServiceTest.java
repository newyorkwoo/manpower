package com.manpower.attendance.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.manpower.AbstractIntegrationTest;
import com.manpower.attendance.dto.PunchRequest;
import com.manpower.attendance.entity.AnomalyReason;
import com.manpower.attendance.entity.PunchType;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class PunchServiceTest extends AbstractIntegrationTest {

    private static final org.locationtech.jts.geom.Point CENTER = GeoPoints.of(121.5645, 25.0330);
    private static final org.locationtech.jts.geom.Point NEARBY = GeoPoints.of(121.5646, 25.0331);

    @Autowired
    private PunchService punchService;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private EmployeeLocationPermissionRepository employeeLocationPermissionRepository;

    @Test
    void aCleanAuthorizedPunchWithinFenceIsNotAnAnomaly() {
        Employee employee = employee();
        Location location = locationRepository.save(Location.circleFence(legalEntity(), "PUNCH-CLEAN", "Site", CENTER, 100));
        grant(employee, location);

        var record = punchService.submitPunch(
                employee, java.util.UUID.randomUUID(),
                new PunchRequest(location.getId(), PunchType.CLOCK_IN, NEARBY, 10.0, "DEVICE-CLEAN", null, false),
                new MockHttpServletRequest());

        assertThat(record.isAnomaly()).isFalse();
        assertThat(record.isWithinFence()).isTrue();
        assertThat(record.isAuthorizedLocation()).isTrue();
        assertThat(record.getAnomalyReasons()).isEmpty();
    }

    @Test
    void punchingAtAnUnauthorizedLocationIsFlaggedButStillRecorded() {
        Employee employee = employee();
        Location location = locationRepository.save(Location.circleFence(legalEntity(), "PUNCH-UNAUTH", "Site", CENTER, 100));
        // No grant created -- employee has no permission at this location.

        var record = punchService.submitPunch(
                employee, java.util.UUID.randomUUID(),
                new PunchRequest(location.getId(), PunchType.CLOCK_IN, NEARBY, 10.0, "DEVICE-UNAUTH", null, false),
                new MockHttpServletRequest());

        assertThat(record.isAnomaly()).isTrue();
        assertThat(record.getAnomalyReasons()).contains(AnomalyReason.UNAUTHORIZED_LOCATION.name());
    }

    @Test
    void mockLocationIsRejectedOutrightAndCreatesNoRecord() {
        Employee employee = employee();
        Location location = locationRepository.save(Location.circleFence(legalEntity(), "PUNCH-MOCK", "Site", CENTER, 100));
        grant(employee, location);

        assertThatThrownBy(() -> punchService.submitPunch(
                        employee, java.util.UUID.randomUUID(),
                        new PunchRequest(location.getId(), PunchType.CLOCK_IN, NEARBY, 10.0, "DEVICE-MOCK", null, true),
                        new MockHttpServletRequest()))
                .isInstanceOf(MockLocationDetectedException.class);
    }

    @Test
    void lowGpsAccuracyIsFlaggedAsAnomaly() {
        Employee employee = employee();
        Location location = locationRepository.save(Location.circleFence(legalEntity(), "PUNCH-GPS", "Site", CENTER, 100));
        grant(employee, location);

        var record = punchService.submitPunch(
                employee, java.util.UUID.randomUUID(),
                new PunchRequest(location.getId(), PunchType.CLOCK_IN, NEARBY, 250.0, "DEVICE-GPS", null, false),
                new MockHttpServletRequest());

        assertThat(record.getAnomalyReasons()).contains(AnomalyReason.LOW_GPS_ACCURACY.name());
    }

    @Test
    void secondPunchAtADifferentLocationOnTheSameDayIsFlaggedCrossLocation() {
        Employee employee = employee();
        Location siteA = locationRepository.save(Location.circleFence(legalEntity(), "PUNCH-XLOC-A", "Site A", CENTER, 100));
        Location siteB = locationRepository.save(Location.circleFence(legalEntity(), "PUNCH-XLOC-B", "Site B", CENTER, 100));
        grant(employee, siteA);
        grant(employee, siteB);

        punchService.submitPunch(
                employee, java.util.UUID.randomUUID(),
                new PunchRequest(siteA.getId(), PunchType.CLOCK_IN, NEARBY, 10.0, "DEVICE-XLOC", null, false),
                new MockHttpServletRequest());
        var second = punchService.submitPunch(
                employee, java.util.UUID.randomUUID(),
                new PunchRequest(siteB.getId(), PunchType.CLOCK_OUT, NEARBY, 10.0, "DEVICE-XLOC", null, false),
                new MockHttpServletRequest());

        assertThat(second.getAnomalyReasons()).contains(AnomalyReason.CROSS_LOCATION.name());
    }

    private void grant(Employee employee, Location location) {
        employeeLocationPermissionRepository.save(
                new EmployeeLocationPermission(employee, location, PermissionSource.INDIVIDUAL, GrantType.GRANT));
    }

    private LegalEntity legalEntity() {
        return legalEntityRepository.save(new LegalEntity("PUNCH-LE-" + System.nanoTime() % 100000, "Punch Co", "12345678"));
    }

    private Employee employee() {
        LegalEntity le = legalEntity();
        Department dept = departmentRepository.save(new Department(le, "PUNCH-D-" + System.nanoTime() % 100000, "Dept"));
        return employeeService.create(new EmployeeCreateRequest(
                "PUNCH-E-" + System.nanoTime(), "Punch Test Employee",
                "A" + (100000000 + (System.nanoTime() % 900000000)),
                le.getId(), dept.getId(), null, null, LocalDate.of(2020, 1, 1)));
    }
}
