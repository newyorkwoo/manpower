package com.manpower.leave.web;

import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.accounts.security.CurrentUserService;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.employees.service.EmployeeVisibilityService;
import com.manpower.leave.dto.LeaveRequestCreateRequest;
import com.manpower.leave.dto.LeaveRequestResponse;
import com.manpower.leave.entity.LeaveRequest;
import com.manpower.leave.entity.LeaveType;
import com.manpower.leave.repository.LeaveRequestRepository;
import com.manpower.leave.repository.LeaveTypeRepository;
import com.manpower.leave.service.LeaveRequestService;
import com.manpower.leave.service.LeaveRequestSubmissionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Self-service only (GET/POST) + a client-side preview action -- the server always recomputes days on save regardless of what the preview showed. */
@RestController
@RequestMapping("/api/leave-requests")
public class LeaveRequestController {

    private final LeaveRequestRepository leaveRequestRepository;
    private final LeaveRequestService leaveRequestService;
    private final LeaveRequestSubmissionService leaveRequestSubmissionService;
    private final LeaveTypeRepository leaveTypeRepository;
    private final EmployeeRepository employeeRepository;
    private final EmployeeVisibilityService employeeVisibilityService;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;

    public LeaveRequestController(
            LeaveRequestRepository leaveRequestRepository,
            LeaveRequestService leaveRequestService,
            LeaveRequestSubmissionService leaveRequestSubmissionService,
            LeaveTypeRepository leaveTypeRepository,
            EmployeeRepository employeeRepository,
            EmployeeVisibilityService employeeVisibilityService,
            UserRepository userRepository,
            CurrentUserService currentUserService) {
        this.leaveRequestRepository = leaveRequestRepository;
        this.leaveRequestService = leaveRequestService;
        this.leaveRequestSubmissionService = leaveRequestSubmissionService;
        this.leaveTypeRepository = leaveTypeRepository;
        this.employeeRepository = employeeRepository;
        this.employeeVisibilityService = employeeVisibilityService;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public Page<LeaveRequestResponse> list(Pageable pageable) {
        List<UUID> visibleEmployeeIds = employeeRepository
                .findAll(employeeVisibilityService.visibleTo(currentUserService.requireCurrentUserId(), LocalDate.now()))
                .stream().map(Employee::getId).toList();
        return leaveRequestRepository
                .findAll((root, query, cb) -> root.get("employee").get("id").in(visibleEmployeeIds), pageable)
                .map(LeaveRequestController::toResponse);
    }

    @GetMapping("/calculate-days")
    public java.util.Map<String, Integer> calculateDays(
            @RequestParam @NotNull LocalDate startDate, @RequestParam @NotNull LocalDate endDate) {
        Employee employee = currentEmployee();
        int days = leaveRequestService.countLeaveDays(startDate, endDate, employee.getLegalEntity().getId());
        return java.util.Map.of("days", days);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public LeaveRequestResponse create(@Valid @RequestBody LeaveRequestCreateRequest request) {
        Employee employee = currentEmployee();
        User requester = userRepository.findById(currentUserService.requireCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        LeaveType leaveType = leaveTypeRepository.findById(request.leaveTypeId())
                .orElseThrow(() -> new ResourceNotFoundException("Leave type not found: " + request.leaveTypeId()));

        LeaveRequest leaveRequest = leaveRequestSubmissionService.submit(
                requester, employee, leaveType, request.startDate(), request.endDate(), request.reason());
        return toResponse(leaveRequest);
    }

    private Employee currentEmployee() {
        return employeeRepository.findByUserId(currentUserService.requireCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("No employee record linked to this account"));
    }

    private static LeaveRequestResponse toResponse(LeaveRequest r) {
        return new LeaveRequestResponse(
                r.getId(), r.getEmployee().getId(), r.getLeaveType().getId(), r.getStartDate(), r.getEndDate(),
                r.getDays(), r.getReason(), r.getStatus());
    }
}
