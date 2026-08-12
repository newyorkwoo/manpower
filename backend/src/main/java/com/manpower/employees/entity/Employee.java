package com.manpower.employees.entity;

import com.manpower.accounts.entity.User;
import com.manpower.common.crypto.EncryptedStringConverter;
import com.manpower.common.entity.TimestampedEntity;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.JobGroup;
import com.manpower.organizations.entity.LegalEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * nationalId/nationalIdIndex are deliberately NOT computed inside this entity (unlike
 * the Django project's Employee.save() override) -- computing the blind index needs
 * BlindIndexService, a Spring bean, and JPA entities here stay plain persistence
 * objects with no service dependencies. EmployeeService.create()/updateNationalId()
 * compute both together and must always be called together; see its javadoc.
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "employees_employee")
public class Employee extends TimestampedEntity {

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "employee_no", nullable = false, unique = true, length = 32)
    private String employeeNo;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "legal_entity_id", nullable = false)
    private LegalEntity legalEntity;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "department_id", nullable = false)
    private Department department;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_group_id")
    private JobGroup jobGroup;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manager_id")
    private Employee manager;

    @Column(nullable = false)
    private String name;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "national_id", nullable = false)
    private String nationalId;

    @Column(name = "national_id_index", nullable = false, unique = true, length = 64)
    private String nationalIdIndex;

    @Column(name = "hire_date", nullable = false)
    private LocalDate hireDate;

    @Column(name = "termination_date")
    private LocalDate terminationDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_status", nullable = false, length = 16)
    private EmploymentStatus employmentStatus = EmploymentStatus.ACTIVE;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    public Employee(String employeeNo, LegalEntity legalEntity, Department department, String name, LocalDate hireDate) {
        this.employeeNo = employeeNo;
        this.legalEntity = legalEntity;
        this.department = department;
        this.name = name;
        this.hireDate = hireDate;
    }
}
