package com.manpower.employees.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.manpower.AbstractIntegrationTest;
import com.manpower.common.exception.DomainValidationException;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.time.LocalDate;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class EmployeeServiceTest extends AbstractIntegrationTest {

    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private EmployeeRepository employeeRepository;
    @Autowired
    private LegalEntityRepository legalEntityRepository;
    @Autowired
    private DepartmentRepository departmentRepository;
    @Autowired
    private DataSource dataSource;

    @Test
    void createStoresAMatchingBlindIndexAndEncryptsNationalIdAtRest() {
        Department department = seedDepartment();

        Employee employee = employeeService.create(new EmployeeCreateRequest(
                "E-CREATE-001", "王小明", "A123456789",
                department.getLegalEntity().getId(), department.getId(), null, null, LocalDate.of(2020, 1, 1)));
        employeeRepository.flush();

        assertThat(employee.getNationalId()).isEqualTo("A123456789");
        assertThat(employee.getNationalIdIndex()).isNotBlank();

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String rawColumnValue = jdbc.queryForObject(
                "SELECT national_id FROM employees_employee WHERE id = ?", String.class, employee.getId());
        assertThat(rawColumnValue).isNotEqualTo("A123456789");
    }

    @Test
    void creatingASecondEmployeeWithTheSameNationalIdFailsLoudly() {
        Department department = seedDepartment();
        employeeService.create(new EmployeeCreateRequest(
                "E-DUP-001", "王小明", "A123456789",
                department.getLegalEntity().getId(), department.getId(), null, null, LocalDate.of(2020, 1, 1)));

        assertThatThrownBy(() -> employeeService.create(new EmployeeCreateRequest(
                        "E-DUP-002", "李小華", "A123456789",
                        department.getLegalEntity().getId(), department.getId(), null, null, LocalDate.of(2021, 1, 1))))
                .isInstanceOf(DomainValidationException.class);
    }

    private Department seedDepartment() {
        LegalEntity legalEntity =
                legalEntityRepository.save(new LegalEntity("LE-EMP-" + System.nanoTime(), "Test Co", "12345678"));
        return departmentRepository.save(new Department(legalEntity, "DEPT-" + System.nanoTime(), "Test Dept"));
    }
}
