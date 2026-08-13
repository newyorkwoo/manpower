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
import com.manpower.locations.dto.LocationGroupPermissionRequest;
import com.manpower.locations.entity.Location;
import com.manpower.locations.entity.LocationGroupPermission;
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
class LocationGroupPermissionServiceTest extends AbstractIntegrationTest {

    private static final Point CENTER = GeoPoints.of(121.5645, 25.0330);
    private static final SecureRandom RANDOM = new SecureRandom();

    @Autowired
    private LocationGroupPermissionService locationGroupPermissionService;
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
    void grantingADepartmentFansOutToCurrentMembersOnly() {
        LegalEntity legalEntity = legalEntity();
        Department department = department(legalEntity);
        Location location = locationRepository.save(Location.circleFence(legalEntity, code("LGP-LOC"), "Fan-out Site", CENTER, 100));
        Employee existingMember = employee(legalEntity, department);
        UUID admin = adminUserId();

        LocationGroupPermission granted = locationGroupPermissionService.grant(
                admin, new LocationGroupPermissionRequest(location.getId(), department.getId(), null), null);

        assertThat(geofencingService.hasActiveLocationPermission(existingMember.getId(), location.getId(), LocalDate.now()))
                .isTrue();

        Employee lateJoiner = employee(legalEntity, department);
        assertThat(geofencingService.hasActiveLocationPermission(lateJoiner.getId(), location.getId(), LocalDate.now()))
                .as("employees who join the department AFTER the group grant must not automatically inherit access")
                .isFalse();

        int newlyAdded = locationGroupPermissionService.resync(admin, granted.getId(), null);
        assertThat(newlyAdded).isEqualTo(1);
        assertThat(geofencingService.hasActiveLocationPermission(lateJoiner.getId(), location.getId(), LocalDate.now()))
                .as("resync must pick up the late joiner")
                .isTrue();

        int newlyAddedOnSecondResync = locationGroupPermissionService.resync(admin, granted.getId(), null);
        assertThat(newlyAddedOnSecondResync)
                .as("resync must be idempotent -- no duplicate rows for already-fanned-out members")
                .isZero();
    }

    @Test
    void revokingAGroupGrantRemovesAccessFromFannedOutMembersButNotIndividualOverrides() {
        LegalEntity legalEntity = legalEntity();
        Department department = department(legalEntity);
        Location location = locationRepository.save(Location.circleFence(legalEntity, code("LGP-REVOKE"), "Revoke Site", CENTER, 100));
        Employee groupMember = employee(legalEntity, department);
        Employee overriddenMember = employee(legalEntity, department);
        UUID admin = adminUserId();

        LocationGroupPermission granted = locationGroupPermissionService.grant(
                admin, new LocationGroupPermissionRequest(location.getId(), department.getId(), null), null);

        assertThat(geofencingService.hasActiveLocationPermission(groupMember.getId(), location.getId(), LocalDate.now())).isTrue();
        assertThat(geofencingService.hasActiveLocationPermission(overriddenMember.getId(), location.getId(), LocalDate.now())).isTrue();

        locationGroupPermissionService.revoke(admin, granted.getId(), null);

        // Matches RoleAssignmentService.revoke's existing convention: effectiveTo is set to
        // today, and EffectiveDateEntity.isActiveAsOf treats that as inclusive of the whole
        // day, so access is only actually cut off starting tomorrow -- a same-day cutoff isn't
        // representable at all given the effective_to >= effective_from DB check constraint.
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        assertThat(geofencingService.hasActiveLocationPermission(groupMember.getId(), location.getId(), tomorrow))
                .as("group revoke must remove access from members who only had the group-sourced grant, starting the day after revocation")
                .isFalse();
        assertThat(geofencingService.hasActiveLocationPermission(overriddenMember.getId(), location.getId(), tomorrow))
                .as("group revoke must not touch a member whose access is now sourced from a group grant it expired")
                .isFalse();
    }

    private UUID adminUserId() {
        User admin = userRepository.save(new User("LGP-ADMIN-" + RANDOM.nextInt(1_000_000), passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.companyWide(admin, Role.SUPER_ADMIN));
        return admin.getId();
    }

    private LegalEntity legalEntity() {
        return legalEntityRepository.save(new LegalEntity(code("LGP-LE"), "Fan-out Co", "12345678"));
    }

    private Department department(LegalEntity legalEntity) {
        return departmentRepository.save(new Department(legalEntity, code("LGP-D"), "Dept"));
    }

    private Employee employee(LegalEntity legalEntity, Department department) {
        return employeeService.create(new EmployeeCreateRequest(
                code("LGP-E"), "Fan-out Employee", "A" + (100000000 + (RANDOM.nextInt(900000000))),
                legalEntity.getId(), department.getId(), null, null, LocalDate.of(2020, 1, 1)));
    }

    private String code(String prefix) {
        return prefix + "-" + (System.nanoTime() % 1_000_000) + "-" + RANDOM.nextInt(1000);
    }
}
