package com.manpower.approvals.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.approvals.entity.ApprovalStatus;
import com.manpower.approvals.entity.ApprovalStep;
import com.manpower.approvals.entity.ApprovalStepStatus;
import com.manpower.approvals.repository.ApprovalStepRepository;
import com.manpower.attendance.entity.PunchCorrectionRequest;
import com.manpower.attendance.entity.PunchCorrectionRequestStatus;
import com.manpower.attendance.entity.PunchType;
import com.manpower.attendance.repository.PunchCorrectionRequestRepository;
import com.manpower.common.approval.ApprovalTargetType;
import com.manpower.common.exception.DomainValidationException;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.employees.service.EmployeeService;
import com.manpower.locations.entity.Location;
import com.manpower.locations.geo.GeoPoints;
import com.manpower.locations.repository.LocationRepository;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class ApprovalServiceTest extends AbstractIntegrationTest {

    @Autowired
    private ApprovalService approvalService;
    @Autowired
    private ApprovalStepRepository approvalStepRepository;
    @Autowired
    private PunchCorrectionRequestRepository punchCorrectionRequestRepository;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private LocationRepository locationRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void approvingTheFinalStepAppliesTheCorrectionAndMarksTheFlowApproved() {
        Fixture fx = fixture("APR-OK");

        var flow = approvalService.startApprovalFlow(
                fx.requester(), ApprovalTargetType.PUNCH_CORRECTION_REQUEST, fx.correction().getId(), fx.correction());
        ApprovalStep step = onlyStep(flow.getId());

        approvalService.advanceApprovalFlow(step, true, fx.managerUser(), "looks good", new MockHttpServletRequest());

        var refreshedFlow = approvalStepRepository.findById(step.getId()).orElseThrow().getApprovalFlow();
        assertThat(refreshedFlow.getStatus()).isEqualTo(ApprovalStatus.APPROVED);
        var correction = punchCorrectionRequestRepository.findById(fx.correction().getId()).orElseThrow();
        assertThat(correction.getStatus()).isEqualTo(PunchCorrectionRequestStatus.APPROVED);
    }

    @Test
    void rejectingAStepRejectsTheFlowAndTheUnderlyingRequestWithoutApplyingIt() {
        Fixture fx = fixture("APR-REJECT");

        var flow = approvalService.startApprovalFlow(
                fx.requester(), ApprovalTargetType.PUNCH_CORRECTION_REQUEST, fx.correction().getId(), fx.correction());
        ApprovalStep step = onlyStep(flow.getId());

        approvalService.advanceApprovalFlow(step, false, fx.managerUser(), "not valid", new MockHttpServletRequest());

        var correction = punchCorrectionRequestRepository.findById(fx.correction().getId()).orElseThrow();
        assertThat(correction.getStatus()).isEqualTo(PunchCorrectionRequestStatus.REJECTED);
    }

    @Test
    void someoneWhoIsNotTheApproverCannotAct() {
        Fixture fx = fixture("APR-WRONGUSER");
        var flow = approvalService.startApprovalFlow(
                fx.requester(), ApprovalTargetType.PUNCH_CORRECTION_REQUEST, fx.correction().getId(), fx.correction());
        ApprovalStep step = onlyStep(flow.getId());
        User stranger = userRepository.save(new User("APR-STRANGER-" + System.nanoTime() % 100000, passwordEncoder.encode("x")));

        assertThatThrownBy(() -> approvalService.guardCanAct(step, stranger)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void aStepThatHasAlreadyBeenActedOnCannotBeActedOnAgain() {
        Fixture fx = fixture("APR-DOUBLE");
        var flow = approvalService.startApprovalFlow(
                fx.requester(), ApprovalTargetType.PUNCH_CORRECTION_REQUEST, fx.correction().getId(), fx.correction());
        ApprovalStep step = onlyStep(flow.getId());
        approvalService.advanceApprovalFlow(step, true, fx.managerUser(), "", new MockHttpServletRequest());

        assertThatThrownBy(() -> approvalService.guardCanAct(step, fx.managerUser()))
                .isInstanceOf(DomainValidationException.class);
    }

    private ApprovalStep onlyStep(java.util.UUID flowId) {
        return approvalStepRepository.findAll().stream()
                .filter(s -> s.getApprovalFlow().getId().equals(flowId))
                .findFirst()
                .orElseThrow();
    }

    private record Fixture(User requester, User managerUser, PunchCorrectionRequest correction) {
    }

    private Fixture fixture(String prefix) {
        LegalEntity le = legalEntityRepository.save(new LegalEntity(prefix + "-LE-" + System.nanoTime() % 100000, "Co", "12345678"));
        Department dept = departmentRepository.save(new Department(le, prefix + "-D-" + System.nanoTime() % 100000, "Dept"));
        User managerUser = userRepository.save(new User(prefix + "-MGR-" + System.nanoTime() % 100000, passwordEncoder.encode("x")));
        Employee managerEmployee = employeeService.create(new EmployeeCreateRequest(
                prefix + "-MGR-EMP-" + System.nanoTime() % 100000, "Manager", "A" + (100000000 + (System.nanoTime() % 900000000)),
                le.getId(), dept.getId(), null, null, LocalDate.of(2018, 1, 1)));
        managerEmployee.setUser(managerUser);
        employeeRepository.save(managerEmployee);
        dept.setManager(managerEmployee);
        departmentRepository.save(dept);

        Employee employee = employeeService.create(new EmployeeCreateRequest(
                prefix + "-EMP-" + System.nanoTime() % 100000, "Requester", "A" + (200000000 + (System.nanoTime() % 700000000)),
                le.getId(), dept.getId(), null, null, LocalDate.of(2021, 1, 1)));
        User requesterUser = userRepository.save(new User(prefix + "-REQ-" + System.nanoTime() % 100000, passwordEncoder.encode("x")));
        employee.setUser(requesterUser);
        employeeRepository.save(employee);

        Location location = locationRepository.save(
                Location.circleFence(le, prefix + "-LOC-" + System.nanoTime() % 100000, "Site", GeoPoints.of(121.5, 25.0), 100));

        PunchCorrectionRequest correction = punchCorrectionRequestRepository.save(PunchCorrectionRequest.add(
                employee, location, PunchType.CLOCK_IN, OffsetDateTime.now().minusHours(1), "忘記打卡"));

        return new Fixture(requesterUser, managerUser, correction);
    }
}
