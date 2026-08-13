package com.manpower.employees.repository;

import com.manpower.employees.entity.Employee;
import com.manpower.employees.entity.EmploymentStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface EmployeeRepository extends JpaRepository<Employee, UUID>, JpaSpecificationExecutor<Employee> {

    Optional<Employee> findByEmployeeNo(String employeeNo);

    Optional<Employee> findByUserId(UUID userId);

    List<Employee> findByUserIdIn(Collection<UUID> userIds);

    boolean existsByNationalIdIndex(String nationalIdIndex);

    List<Employee> findByEmploymentStatus(EmploymentStatus employmentStatus);

    /** Group-location-permission fan-out (LocationGroupPermissionService) needs the current member roster of a department/job-group -- inactive employees are deliberately excluded, matching GeofencingService's own scope. */
    List<Employee> findByDepartmentIdAndActiveTrue(UUID departmentId);

    List<Employee> findByJobGroupIdAndActiveTrue(UUID jobGroupId);
}
