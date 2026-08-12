package com.manpower.employees.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.Role;
import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.RoleAssignmentRepository;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class EmployeeVisibilityServiceTest extends AbstractIntegrationTest {

    @Autowired
    private EmployeeVisibilityService employeeVisibilityService;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleAssignmentRepository roleAssignmentRepository;

    @Test
    void companyWideRoleSeesEmployeesAcrossLegalEntities() {
        LegalEntity le1 = legalEntity("VIS-CW-1");
        LegalEntity le2 = legalEntity("VIS-CW-2");
        Department d1 = department(le1, "VIS-CW-D1");
        Department d2 = department(le2, "VIS-CW-D2");
        employee(d1, "VIS-CW-E1", "A100000001");
        employee(d2, "VIS-CW-E2", "A100000002");

        User admin = userRepository.save(new User("VIS-CW-ADMIN", "x"));
        roleAssignmentRepository.save(RoleAssignment.companyWide(admin, Role.SUPER_ADMIN));

        List<Employee> visible = employeeRepository.findAll(
                employeeVisibilityService.visibleTo(admin.getId(), LocalDate.now()));

        assertThat(visible).extracting(Employee::getEmployeeNo).contains("VIS-CW-E1", "VIS-CW-E2");
    }

    @Test
    void legalEntityScopedRoleOnlySeesThatLegalEntity() {
        LegalEntity le1 = legalEntity("VIS-LE-1");
        LegalEntity le2 = legalEntity("VIS-LE-2");
        Department d1 = department(le1, "VIS-LE-D1");
        Department d2 = department(le2, "VIS-LE-D2");
        employee(d1, "VIS-LE-E1", "A200000001");
        employee(d2, "VIS-LE-E2", "A200000002");

        User manager = userRepository.save(new User("VIS-LE-MGR", "x"));
        roleAssignmentRepository.save(RoleAssignment.forLegalEntity(manager, Role.SYSTEM_ADMIN, le1.getId()));

        List<Employee> visible = employeeRepository.findAll(
                employeeVisibilityService.visibleTo(manager.getId(), LocalDate.now()));

        assertThat(visible).extracting(Employee::getEmployeeNo).contains("VIS-LE-E1");
        assertThat(visible).extracting(Employee::getEmployeeNo).doesNotContain("VIS-LE-E2");
    }

    @Test
    void departmentScopedRoleSeesSubtreeOnly() {
        LegalEntity le = legalEntity("VIS-DEPT-LE");
        Department parent = department(le, "VIS-DEPT-PARENT");
        Department child = department(le, "VIS-DEPT-CHILD");
        child.setParent(parent);
        departmentRepository.save(child);
        Department unrelated = department(le, "VIS-DEPT-UNRELATED");
        employee(parent, "VIS-DEPT-E1", "A300000001");
        employee(child, "VIS-DEPT-E2", "A300000002");
        employee(unrelated, "VIS-DEPT-E3", "A300000003");

        User manager = userRepository.save(new User("VIS-DEPT-MGR", "x"));
        roleAssignmentRepository.save(RoleAssignment.forDepartment(manager, Role.DEPT_MANAGER, parent.getId()));

        List<Employee> visible = employeeRepository.findAll(
                employeeVisibilityService.visibleTo(manager.getId(), LocalDate.now()));

        assertThat(visible).extracting(Employee::getEmployeeNo).contains("VIS-DEPT-E1", "VIS-DEPT-E2");
        assertThat(visible).extracting(Employee::getEmployeeNo).doesNotContain("VIS-DEPT-E3");
    }

    @Test
    void selfScopedRoleSeesOnlyOwnEmployeeRecord() {
        LegalEntity le = legalEntity("VIS-SELF-LE");
        Department dept = department(le, "VIS-SELF-DEPT");
        User self = userRepository.save(new User("VIS-SELF-USER", "x"));
        Employee own = employee(dept, "VIS-SELF-OWN", "A400000001");
        own.setUser(self);
        employeeRepository.save(own);
        employee(dept, "VIS-SELF-OTHER", "A400000002");

        roleAssignmentRepository.save(RoleAssignment.self(self, Role.EMPLOYEE));

        List<Employee> visible = employeeRepository.findAll(
                employeeVisibilityService.visibleTo(self.getId(), LocalDate.now()));

        assertThat(visible).extracting(Employee::getEmployeeNo).containsExactly("VIS-SELF-OWN");
    }

    @Test
    void noActiveRoleAssignmentSeesNothing() {
        User user = userRepository.save(new User("VIS-NONE-USER", "x"));

        List<Employee> visible = employeeRepository.findAll(
                employeeVisibilityService.visibleTo(user.getId(), LocalDate.now()));

        assertThat(visible).isEmpty();
    }

    private LegalEntity legalEntity(String code) {
        return legalEntityRepository.save(new LegalEntity(code, code, "12345678"));
    }

    private Department department(LegalEntity legalEntity, String code) {
        return departmentRepository.save(new Department(legalEntity, code, code));
    }

    private Employee employee(Department department, String employeeNo, String nationalId) {
        return employeeService.create(new EmployeeCreateRequest(
                employeeNo, employeeNo, nationalId,
                department.getLegalEntity().getId(), department.getId(), null, null, LocalDate.of(2020, 1, 1)));
    }
}
