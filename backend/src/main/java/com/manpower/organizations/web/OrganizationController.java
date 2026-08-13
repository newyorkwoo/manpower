package com.manpower.organizations.web;

import com.manpower.organizations.dto.DepartmentResponse;
import com.manpower.organizations.dto.JobGroupResponse;
import com.manpower.organizations.dto.LegalEntityResponse;
import com.manpower.organizations.entity.Department;
import com.manpower.organizations.entity.JobGroup;
import com.manpower.organizations.entity.LegalEntity;
import com.manpower.organizations.repository.DepartmentRepository;
import com.manpower.organizations.repository.JobGroupRepository;
import com.manpower.organizations.repository.LegalEntityRepository;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Reference data, open to all authenticated users -- every admin form (Holiday's legal
 * entity picker, RoleAssignment's legal-entity/department scope pickers, Employee
 * onboarding) needs to resolve a legal entity or department id to a human-readable
 * name. Neither had any API surface at all before Phase F7; Django Admin's built-in
 * model list views covered this for free, and the Java rewrite never replaced it.
 */
@RestController
public class OrganizationController {

    private final LegalEntityRepository legalEntityRepository;
    private final DepartmentRepository departmentRepository;
    private final JobGroupRepository jobGroupRepository;

    public OrganizationController(
            LegalEntityRepository legalEntityRepository,
            DepartmentRepository departmentRepository,
            JobGroupRepository jobGroupRepository) {
        this.legalEntityRepository = legalEntityRepository;
        this.departmentRepository = departmentRepository;
        this.jobGroupRepository = jobGroupRepository;
    }

    @GetMapping("/api/legal-entities")
    public List<LegalEntityResponse> legalEntities() {
        return legalEntityRepository.findAll().stream()
                .sorted(Comparator.comparing(LegalEntity::getCode))
                .map(le -> new LegalEntityResponse(le.getId(), le.getCode(), le.getName(), le.isActive()))
                .toList();
    }

    @GetMapping("/api/departments")
    public List<DepartmentResponse> departments(@RequestParam(required = false) UUID legalEntityId) {
        var departments = legalEntityId == null
                ? departmentRepository.findAll()
                : departmentRepository.findAll().stream()
                        .filter(d -> d.getLegalEntity().getId().equals(legalEntityId))
                        .toList();
        return departments.stream()
                .sorted(Comparator.comparing(Department::getCode))
                .map(d -> new DepartmentResponse(
                        d.getId(), d.getLegalEntity().getId(), d.getCode(), d.getName(),
                        d.getParent() == null ? null : d.getParent().getId(), d.isActive()))
                .toList();
    }

    @GetMapping("/api/job-groups")
    public List<JobGroupResponse> jobGroups() {
        return jobGroupRepository.findAll().stream()
                .sorted(Comparator.comparing(JobGroup::getCode))
                .map(jg -> new JobGroupResponse(jg.getId(), jg.getCode(), jg.getName(), jg.isActive()))
                .toList();
    }
}
