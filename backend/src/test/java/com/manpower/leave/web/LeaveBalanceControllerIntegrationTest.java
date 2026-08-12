package com.manpower.leave.web;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.manpower.AbstractIntegrationTest;
import com.manpower.accounts.entity.Role;
import com.manpower.accounts.entity.RoleAssignment;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.RoleAssignmentRepository;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.common.security.JwtService;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.service.EmployeeService;
import com.manpower.leave.entity.LeaveBalance;
import com.manpower.leave.entity.LeaveType;
import com.manpower.leave.repository.LeaveBalanceRepository;
import com.manpower.leave.repository.LeaveTypeRepository;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Transactional
class LeaveBalanceControllerIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private JwtService jwtService;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private RoleAssignmentRepository roleAssignmentRepository;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private LeaveTypeRepository leaveTypeRepository;
    @Autowired
    private LeaveBalanceRepository leaveBalanceRepository;

    @Test
    void nonAdminCannotListOrAdjustLeaveBalances() throws Exception {
        User employee = userRepository.save(new User("LB-EMP-001", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.self(employee, Role.EMPLOYEE));
        String token = jwtService.issueAccessToken(employee.getId(), List.of("EMPLOYEE"));

        mockMvc.perform(get("/api/leave-balances").param("employeeNo", "LB-EMP-001")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanListAndAdjustAnEmployeesLeaveBalance() throws Exception {
        User admin = userRepository.save(new User("LB-ADMIN-001", passwordEncoder.encode("x")));
        roleAssignmentRepository.save(RoleAssignment.companyWide(admin, Role.SYSTEM_ADMIN));
        String adminToken = jwtService.issueAccessToken(admin.getId(), List.of("SYSTEM_ADMIN"));

        LegalEntity legalEntity = legalEntityRepository.save(new LegalEntity("LB-LE", "Co", "12345678"));
        Department department = departmentRepository.save(new Department(legalEntity, "LB-D", "Dept"));
        Employee employee = employeeService.create(new EmployeeCreateRequest(
                "LB-TARGET-001", "餘額測試員工", "A" + (100000000 + (System.nanoTime() % 900000000)),
                legalEntity.getId(), department.getId(), null, null, LocalDate.of(2022, 1, 1)));
        LeaveType leaveType = leaveTypeRepository.save(new LeaveType("LB-TYPE", "特休"));
        LeaveBalance balance = leaveBalanceRepository.save(new LeaveBalance(
                employee, leaveType, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), new BigDecimal("10")));

        mockMvc.perform(get("/api/leave-balances").param("employeeNo", "LB-TARGET-001")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].employeeNo", is("LB-TARGET-001")))
                .andExpect(jsonPath("$[0].grantedDays", is(10)));

        mockMvc.perform(post("/api/leave-balances/" + balance.getId() + "/adjust")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new AdjustBody(new BigDecimal("14"), null, "年資調整"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.grantedDays", is(14)))
                .andExpect(jsonPath("$.remainingDays", is(14)));
    }

    private record AdjustBody(BigDecimal grantedDays, BigDecimal usedDays, String reason) {
    }
}
