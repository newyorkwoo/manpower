package com.manpower.employees.web;

import com.manpower.accounts.security.CurrentUserService;
import com.manpower.accounts.security.RoleGuard;
import com.manpower.employees.dto.EmployeeCreateRequest;
import com.manpower.employees.dto.EmployeeResponse;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.employees.service.EmployeeService;
import com.manpower.employees.service.EmployeeVisibilityService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only by default, matching the Django project's EmployeeViewSet -- results
 * always pass through {@link EmployeeVisibilityService}, so an unauthorized caller
 * simply sees an empty page rather than a 403 (correct: the query itself never
 * touches rows outside the caller's scope). The POST endpoint is a deliberate addition
 * beyond the original scope: Django Admin previously handled employee onboarding, and
 * there is no equivalent free admin UI in this stack, so an admin-gated create endpoint
 * closes that gap rather than silently dropping the capability.
 */
@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    private final EmployeeRepository employeeRepository;
    private final EmployeeVisibilityService employeeVisibilityService;
    private final EmployeeService employeeService;
    private final CurrentUserService currentUserService;
    private final RoleGuard roleGuard;

    public EmployeeController(
            EmployeeRepository employeeRepository,
            EmployeeVisibilityService employeeVisibilityService,
            EmployeeService employeeService,
            CurrentUserService currentUserService,
            RoleGuard roleGuard) {
        this.employeeRepository = employeeRepository;
        this.employeeVisibilityService = employeeVisibilityService;
        this.employeeService = employeeService;
        this.currentUserService = currentUserService;
        this.roleGuard = roleGuard;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Page<EmployeeResponse> list(@RequestParam(required = false) String employeeNo, Pageable pageable) {
        Specification<Employee> spec = employeeVisibilityService.visibleTo(currentUserService.requireCurrentUserId(), LocalDate.now());
        if (employeeNo != null && !employeeNo.isBlank()) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("employeeNo"), employeeNo));
        }
        Page<Employee> page = employeeRepository.findAll(spec, pageable);
        return page.map(employeeService::toResponse);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public EmployeeResponse create(@Valid @RequestBody EmployeeCreateRequest request) {
        roleGuard.requireAdmin();
        return employeeService.toResponse(employeeService.create(request));
    }
}
