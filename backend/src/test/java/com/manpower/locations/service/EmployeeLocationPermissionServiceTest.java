package com.manpower.locations.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.Role;
import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.RoleAssignmentRepository;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.service.EmployeeService;
import com.manpower.locations.dto.EmployeeLocationPermissionRequest;
import com.manpower.locations.entity.GrantType;
import com.manpower.locations.entity.Location;
import com.manpower.locations.entity.PermissionSource;
import com.manpower.locations.geo.GeoPoints;
import com.manpower.locations.repository.LocationRepository;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Point;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class EmployeeLocationPermissionServiceTest extends AbstractIntegrationTest {

    private static final Point CENTER = GeoPoints.of(121.5645, 25.0330);
    private static final SecureRandom RANDOM = new SecureRandom();

    @Autowired
    private EmployeeLocationPermissionService employeeLocationPermissionService;
    @Autowired
    private GeofencingService geofencingService;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleAssignmentRepository roleAssignmentRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void revokeThroughTheServiceOverridesAnExistingIndividualGrantWithoutMutatingIt() {
        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity(code("ELP-LE"), "Revoke Co", "12345678"));
        Department department = departmentRepository.save(new Department(legalEntity, code("ELP-D"), "Dept"));
        Employee employee = employeeService.create(new EmployeeCreateRequest(
                code("ELP-E"), "Revoke Employee", "A" + (100000000 + RANDOM.nextInt(900000000)),
                legalEntity.getId(), department.getId(), null, null, LocalDate.of(2020, 1, 1)));
        Location location = locationRepository.save(Location.circleFence(legalEntity, code("ELP-LOC"), "Revoke Site", CENTER, 100));
        UUID admin = adminUserId();

        UUID grantedId = employeeLocationPermissionService.grant(
                        admin,
                        new EmployeeLocationPermissionRequest(
                                employee.getId(), location.getId(), PermissionSource.INDIVIDUAL, GrantType.GRANT, false, null),
                        null)
                .getId();
        assertThat(geofencingService.hasActiveLocationPermission(employee.getId(), location.getId(), LocalDate.now())).isTrue();

        employeeLocationPermissionService.revoke(admin, grantedId, null);

        assertThat(geofencingService.hasActiveLocationPermission(employee.getId(), location.getId(), LocalDate.now())).isFalse();
    }

    private UUID adminUserId() {
        User admin = userRepository.save(new User("ELP-ADMIN-" + RANDOM.nextInt(1_000_000), passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.companyWide(admin, Role.SUPER_ADMIN));
        return admin.getId();
    }

    private String code(String prefix) {
        return prefix + "-" + (System.nanoTime() % 1_000_000) + "-" + RANDOM.nextInt(1000);
    }
}
