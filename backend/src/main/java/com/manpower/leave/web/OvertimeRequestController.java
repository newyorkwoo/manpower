package com.manpower.leave.web;

import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.accounts.security.CurrentUserService;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.employees.service.EmployeeVisibilityService;
import com.manpower.leave.dto.OvertimeRequestCreateRequest;
import com.manpower.leave.dto.OvertimeRequestResponse;
import com.manpower.leave.entity.OvertimeRequest;
import com.manpower.leave.repository.OvertimeRequestRepository;
import com.manpower.leave.service.OvertimeRequestService;
import com.manpower.leave.service.OvertimeRequestSubmissionService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/overtime-requests")
public class OvertimeRequestController {

    private final OvertimeRequestRepository overtimeRequestRepository;
    private final OvertimeRequestSubmissionService overtimeRequestSubmissionService;
    private final EmployeeRepository employeeRepository;
    private final EmployeeVisibilityService employeeVisibilityService;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;

    public OvertimeRequestController(
            OvertimeRequestRepository overtimeRequestRepository,
            OvertimeRequestSubmissionService overtimeRequestSubmissionService,
            EmployeeRepository employeeRepository,
            EmployeeVisibilityService employeeVisibilityService,
            UserRepository userRepository,
            CurrentUserService currentUserService) {
        this.overtimeRequestRepository = overtimeRequestRepository;
        this.overtimeRequestSubmissionService = overtimeRequestSubmissionService;
        this.employeeRepository = employeeRepository;
        this.employeeVisibilityService = employeeVisibilityService;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public Page<OvertimeRequestResponse> list(Pageable pageable) {
        List<UUID> visibleEmployeeIds = employeeRepository
                .findAll(employeeVisibilityService.visibleTo(currentUserService.requireCurrentUserId(), LocalDate.now()))
                .stream().map(Employee::getId).toList();
        return overtimeRequestRepository
                .findAll((root, query, cb) -> root.get("employee").get("id").in(visibleEmployeeIds), pageable)
                .map(OvertimeRequestController::toResponse);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OvertimeRequestResponse create(@Valid @RequestBody OvertimeRequestCreateRequest request) {
        Employee employee = employeeRepository.findByUserId(currentUserService.requireCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("No employee record linked to this account"));
        User requester = userRepository.findById(currentUserService.requireCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        OvertimeRequest overtimeRequest = overtimeRequestSubmissionService.submit(
                requester, employee, request.date(), request.startTime(), request.endTime(),
                request.hours(), request.dayType(), request.reason());
        return toResponse(overtimeRequest);
    }

    private static OvertimeRequestResponse toResponse(OvertimeRequest r) {
        return new OvertimeRequestResponse(
                r.getId(), r.getEmployee().getId(), r.getDate(), r.getStartTime(), r.getEndTime(),
                r.getHours(), r.getDayType(), r.getPayMultiplierBreakdown(), r.getTotalPayMultiplier(),
                r.getReason(), r.getStatus());
    }
}
