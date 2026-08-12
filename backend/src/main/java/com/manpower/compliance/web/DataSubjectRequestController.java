package com.manpower.compliance.web;

import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.accounts.security.CurrentUserService;
import com.manpower.accounts.security.RoleGuard;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.compliance.dto.DataSubjectRequestCreateRequest;
import com.manpower.compliance.dto.DataSubjectRequestResolveRequest;
import com.manpower.compliance.dto.DataSubjectRequestResponse;
import com.manpower.compliance.repository.DataSubjectRequestRepository;
import com.manpower.compliance.service.DataSubjectRequestService;
import com.manpower.employees.repository.EmployeeRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/data-subject-requests")
public class DataSubjectRequestController {

    private final DataSubjectRequestRepository dataSubjectRequestRepository;
    private final DataSubjectRequestService dataSubjectRequestService;
    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final RoleGuard roleGuard;

    public DataSubjectRequestController(
            DataSubjectRequestRepository dataSubjectRequestRepository,
            DataSubjectRequestService dataSubjectRequestService,
            EmployeeRepository employeeRepository,
            UserRepository userRepository,
            CurrentUserService currentUserService,
            RoleGuard roleGuard) {
        this.dataSubjectRequestRepository = dataSubjectRequestRepository;
        this.dataSubjectRequestService = dataSubjectRequestService;
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
        this.roleGuard = roleGuard;
    }

    @GetMapping
    public List<DataSubjectRequestResponse> mine() {
        var employee = employeeRepository.findByUserId(currentUserService.requireCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("No employee record linked to this account"));
        return dataSubjectRequestRepository
                .findAll((root, query, cb) -> cb.equal(root.get("employee").get("id"), employee.getId()))
                .stream()
                .map(dataSubjectRequestService::toResponse)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DataSubjectRequestResponse create(@Valid @RequestBody DataSubjectRequestCreateRequest request) {
        var employee = employeeRepository.findByUserId(currentUserService.requireCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("No employee record linked to this account"));
        return dataSubjectRequestService.toResponse(dataSubjectRequestService.create(employee, request));
    }

    @GetMapping("/admin")
    public Page<DataSubjectRequestResponse> adminList(Pageable pageable) {
        roleGuard.requireAdmin();
        return dataSubjectRequestRepository.findAll(pageable).map(dataSubjectRequestService::toResponse);
    }

    @PostMapping("/{id}/resolve")
    public DataSubjectRequestResponse resolve(
            @PathVariable UUID id, @Valid @RequestBody DataSubjectRequestResolveRequest request, HttpServletRequest httpRequest) {
        roleGuard.requireAdmin();
        User actor = userRepository.findById(currentUserService.requireCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return dataSubjectRequestService.toResponse(dataSubjectRequestService.resolve(id, request, actor, httpRequest));
    }
}
