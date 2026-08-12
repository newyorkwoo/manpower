package com.manpower.attendance.web;

import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.accounts.security.CurrentUserService;
import com.manpower.attendance.dto.PunchCorrectionCreateRequest;
import com.manpower.attendance.dto.PunchCorrectionResponse;
import com.manpower.attendance.entity.PunchCorrectionRequest;
import com.manpower.attendance.repository.PunchCorrectionRequestRepository;
import com.manpower.attendance.service.PunchCorrectionRequestService;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.employees.service.EmployeeVisibilityService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Self-service only (GET/POST), matching the Django project's SelfServiceRequestMixin restriction. */
@RestController
@RequestMapping("/api/punch-corrections")
public class PunchCorrectionRequestController {

    private final PunchCorrectionRequestRepository punchCorrectionRequestRepository;
    private final PunchCorrectionRequestService punchCorrectionRequestService;
    private final EmployeeRepository employeeRepository;
    private final EmployeeVisibilityService employeeVisibilityService;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;

    public PunchCorrectionRequestController(
            PunchCorrectionRequestRepository punchCorrectionRequestRepository,
            PunchCorrectionRequestService punchCorrectionRequestService,
            EmployeeRepository employeeRepository,
            EmployeeVisibilityService employeeVisibilityService,
            UserRepository userRepository,
            CurrentUserService currentUserService) {
        this.punchCorrectionRequestRepository = punchCorrectionRequestRepository;
        this.punchCorrectionRequestService = punchCorrectionRequestService;
        this.employeeRepository = employeeRepository;
        this.employeeVisibilityService = employeeVisibilityService;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public Page<PunchCorrectionResponse> list(Pageable pageable) {
        List<java.util.UUID> visibleEmployeeIds = employeeRepository
                .findAll(employeeVisibilityService.visibleTo(currentUserService.requireCurrentUserId(), LocalDate.now()))
                .stream()
                .map(Employee::getId)
                .toList();
        return punchCorrectionRequestRepository
                .findAll((root, query, cb) -> root.get("employee").get("id").in(visibleEmployeeIds), pageable)
                .map(punchCorrectionRequestService::toResponse);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PunchCorrectionResponse create(@Valid @RequestBody PunchCorrectionCreateRequest request) {
        var userId = currentUserService.requireCurrentUserId();
        Employee employee = employeeRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("No employee record linked to this account"));
        User requester = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        PunchCorrectionRequest correction = punchCorrectionRequestService.create(employee, requester, request);
        return punchCorrectionRequestService.toResponse(correction);
    }
}
