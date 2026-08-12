package com.manpower.approvals.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.approvals.entity.ApproverDelegation;
import com.manpower.approvals.repository.ApproverDelegationRepository;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.employees.service.EmployeeService;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Proves the escalation chain genuinely walks multiple department levels -- the point
 * of "藉這次改寫真正做出多步簽核". No shipped request type currently sets
 * approvalLevelsRequired above 1 (matches the Django project as of this rewrite), so
 * this tests the resolver directly with maxLevels=2/3 rather than through a full
 * ApprovalService flow, which is the honest way to prove the *capability* independent
 * of today's business configuration.
 */
@Transactional
class EscalationResolverTest extends AbstractIntegrationTest {

    @Autowired
    private EscalationResolver escalationResolver;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private ApproverDelegationRepository approverDelegationRepository;

    @Test
    void resolvesTwoLevelsWalkingUpTheDepartmentTree() {
        LegalEntity le = legalEntity();
        User topManagerUser = user("ESC-TOP-MGR");
        User midManagerUser = user("ESC-MID-MGR");

        Department topDept = departmentRepository.save(new Department(le, "ESC-TOP", "Top"));
        Employee topManagerEmployee = employeeAssignedTo(topDept, "ESC-TOP-EMP");
        linkUser(topManagerEmployee, topManagerUser);
        topDept.setManager(topManagerEmployee);
        departmentRepository.save(topDept);

        Department midDept = departmentRepository.save(new Department(le, "ESC-MID", "Mid"));
        midDept.setParent(topDept);
        Employee midManagerEmployee = employeeAssignedTo(midDept, "ESC-MID-EMP");
        linkUser(midManagerEmployee, midManagerUser);
        midDept.setManager(midManagerEmployee);
        departmentRepository.save(midDept);

        Employee leaf = employeeAssignedTo(midDept, "ESC-LEAF-EMP");

        var chain = escalationResolver.resolveEscalationChain(leaf, 2);

        assertThat(chain).hasSize(2);
        assertThat(chain.get(0).approver().getId()).isEqualTo(midManagerUser.getId());
        assertThat(chain.get(1).approver().getId()).isEqualTo(topManagerUser.getId());
    }

    @Test
    void stopsEarlyWhenTheOrgChartDoesNotGoAsDeepAsRequested() {
        LegalEntity le = legalEntity();
        Department onlyDept = departmentRepository.save(new Department(le, "ESC-SHALLOW", "Shallow"));
        User managerUser = user("ESC-SHALLOW-MGR");
        Employee managerEmployee = employeeAssignedTo(onlyDept, "ESC-SHALLOW-MGR-EMP");
        linkUser(managerEmployee, managerUser);
        onlyDept.setManager(managerEmployee);
        departmentRepository.save(onlyDept);
        Employee leaf = employeeAssignedTo(onlyDept, "ESC-SHALLOW-LEAF");

        var chain = escalationResolver.resolveEscalationChain(leaf, 3);

        assertThat(chain).hasSize(1);
    }

    @Test
    void substitutesAnActiveDelegateForTheManager() {
        LegalEntity le = legalEntity();
        Department dept = departmentRepository.save(new Department(le, "ESC-DELEGATE", "Delegate Dept"));
        User managerUser = user("ESC-DELEGATE-MGR");
        User delegateUser = user("ESC-DELEGATE-SUB");
        Employee managerEmployee = employeeAssignedTo(dept, "ESC-DELEGATE-MGR-EMP");
        linkUser(managerEmployee, managerUser);
        dept.setManager(managerEmployee);
        departmentRepository.save(dept);
        ApproverDelegation delegation = new ApproverDelegation(managerUser, delegateUser);
        approverDelegationRepository.save(delegation);
        Employee leaf = employeeAssignedTo(dept, "ESC-DELEGATE-LEAF");

        var chain = escalationResolver.resolveEscalationChain(leaf, 1);

        assertThat(chain.get(0).approver().getId()).isEqualTo(delegateUser.getId());
        assertThat(chain.get(0).delegatedFrom().getId()).isEqualTo(managerUser.getId());
    }

    @Test
    void raisesWhenNoManagerCanBeResolvedAtAll() {
        LegalEntity le = legalEntity();
        Department dept = departmentRepository.save(new Department(le, "ESC-NOMANAGER", "No Manager"));
        Employee leaf = employeeAssignedTo(dept, "ESC-NOMANAGER-LEAF");

        assertThatThrownBy(() -> escalationResolver.resolveEscalationChain(leaf, 1))
                .isInstanceOf(ApprovalResolutionException.class);
    }

    private LegalEntity legalEntity() {
        return legalEntityRepository.save(new LegalEntity("ESC-LE-" + System.nanoTime() % 100000, "Esc Co", "12345678"));
    }

    private User user(String employeeNo) {
        return userRepository.save(new User(employeeNo, passwordEncoder.encode("x")));
    }

    private Employee employeeAssignedTo(Department department, String employeeNo) {
        return employeeService.create(new EmployeeCreateRequest(
                employeeNo + "-" + System.nanoTime() % 100000, employeeNo, "A" + (100000000 + (System.nanoTime() % 900000000)),
                department.getLegalEntity().getId(), department.getId(), null, null, LocalDate.of(2020, 1, 1)));
    }

    private void linkUser(Employee employee, User user) {
        employee.setUser(user);
        employeeRepository.save(employee);
    }
}
