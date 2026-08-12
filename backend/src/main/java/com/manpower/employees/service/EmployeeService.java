package com.manpower.employees.service;

import com.manpower.common.crypto.BlindIndexService;
import com.manpower.common.exception.DomainValidationException;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.dto.EmployeeResponse;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.JobGroup;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.JobGroupRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final LegalEntityRepository legalEntityRepository;
    private final DepartmentRepository departmentRepository;
    private final JobGroupRepository jobGroupRepository;
    private final BlindIndexService blindIndexService;

    public EmployeeService(
            EmployeeRepository employeeRepository,
            LegalEntityRepository legalEntityRepository,
            DepartmentRepository departmentRepository,
            JobGroupRepository jobGroupRepository,
            BlindIndexService blindIndexService) {
        this.employeeRepository = employeeRepository;
        this.legalEntityRepository = legalEntityRepository;
        this.departmentRepository = departmentRepository;
        this.jobGroupRepository = jobGroupRepository;
        this.blindIndexService = blindIndexService;
    }

    /**
     * nationalId and nationalIdIndex are always set together here -- the blind index
     * must stay in lockstep with the encrypted value, so no other code path sets
     * either field. Duplicate national IDs fail loudly (DomainValidationException) here
     * as a friendly 400; the unique constraint on national_id_index is still the real
     * backstop, matching the Django project's explicit "fail loudly, not silently"
     * choice for this exact case.
     */
    @Transactional
    public Employee create(EmployeeCreateRequest request) {
        String index = blindIndexService.compute(request.nationalId());
        if (employeeRepository.existsByNationalIdIndex(index)) {
            throw new DomainValidationException("An employee with this national ID already exists");
        }

        LegalEntity legalEntity = legalEntityRepository.findById(request.legalEntityId())
                .orElseThrow(() -> new ResourceNotFoundException("Legal entity not found: " + request.legalEntityId()));
        Department department = departmentRepository.findById(request.departmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + request.departmentId()));
        JobGroup jobGroup = request.jobGroupId() == null
                ? null
                : jobGroupRepository.findById(request.jobGroupId())
                        .orElseThrow(() -> new ResourceNotFoundException("Job group not found: " + request.jobGroupId()));
        Employee manager = request.managerId() == null
                ? null
                : employeeRepository.findById(request.managerId())
                        .orElseThrow(() -> new ResourceNotFoundException("Manager not found: " + request.managerId()));

        Employee employee =
                new Employee(request.employeeNo(), legalEntity, department, request.name(), request.hireDate());
        employee.setNationalId(request.nationalId());
        employee.setNationalIdIndex(index);
        employee.setJobGroup(jobGroup);
        employee.setManager(manager);
        return employeeRepository.save(employee);
    }

    public EmployeeResponse toResponse(Employee employee) {
        return new EmployeeResponse(
                employee.getId(),
                employee.getEmployeeNo(),
                employee.getName(),
                employee.getLegalEntity().getId(),
                employee.getDepartment().getId(),
                employee.getDepartment().getName(),
                employee.getJobGroup() == null ? null : employee.getJobGroup().getId(),
                employee.getManager() == null ? null : employee.getManager().getId(),
                employee.getHireDate(),
                employee.getTerminationDate(),
                employee.getEmploymentStatus(),
                employee.isActive(),
                employee.getUser() == null ? null : employee.getUser().getId());
    }
}
