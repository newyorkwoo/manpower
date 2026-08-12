package com.manpower.employees.repository;

import com.manpower.employees.entity.Employee;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface EmployeeRepository extends JpaRepository<Employee, UUID>, JpaSpecificationExecutor<Employee> {

    Optional<Employee> findByEmployeeNo(String employeeNo);

    Optional<Employee> findByUserId(UUID userId);

    boolean existsByNationalIdIndex(String nationalIdIndex);
}
