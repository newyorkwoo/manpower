package com.manpower.attendance.web;

import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.accounts.security.CurrentUserService;
import com.manpower.accounts.security.RoleGuard;
import com.manpower.attendance.dto.PunchResponse;
import com.manpower.attendance.entity.PunchRecord;
import com.manpower.attendance.repository.PunchRecordRepository;
import com.manpower.attendance.service.AnomalyReviewService;
import com.manpower.attendance.service.PunchService;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import com.manpower.employees.service.EmployeeVisibilityService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.transaction.annotation.Transactional;

@RestController
@RequestMapping("/api/punch-records")
public class PunchRecordController {

    private final PunchRecordRepository punchRecordRepository;
    private final EmployeeRepository employeeRepository;
    private final EmployeeVisibilityService employeeVisibilityService;
    private final PunchService punchService;
    private final AnomalyReviewService anomalyReviewService;
    private final RoleGuard roleGuard;
    private final CurrentUserService currentUserService;
    private final UserRepository userRepository;

    public PunchRecordController(
            PunchRecordRepository punchRecordRepository,
            EmployeeRepository employeeRepository,
            EmployeeVisibilityService employeeVisibilityService,
            PunchService punchService,
            AnomalyReviewService anomalyReviewService,
            RoleGuard roleGuard,
            CurrentUserService currentUserService,
            UserRepository userRepository) {
        this.punchRecordRepository = punchRecordRepository;
        this.employeeRepository = employeeRepository;
        this.employeeVisibilityService = employeeVisibilityService;
        this.punchService = punchService;
        this.anomalyReviewService = anomalyReviewService;
        this.roleGuard = roleGuard;
        this.currentUserService = currentUserService;
        this.userRepository = userRepository;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Page<PunchResponse> list(
            @RequestParam(required = false) Boolean isAnomaly,
            @RequestParam(required = false) Boolean isReviewed,
            Pageable pageable) {
        List<UUID> visibleEmployeeIds = employeeRepository
                .findAll(employeeVisibilityService.visibleTo(currentUserService.requireCurrentUserId(), LocalDate.now()))
                .stream()
                .map(Employee::getId)
                .toList();

        Specification<PunchRecord> spec = (root, query, cb) -> root.get("employee").get("id").in(visibleEmployeeIds);
        if (isAnomaly != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("anomaly"), isAnomaly));
        }
        if (isReviewed != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("reviewed"), isReviewed));
        }

        return punchRecordRepository.findAll(spec, pageable).map(punchService::toResponse);
    }

    @PostMapping("/{id}/review")
    @Transactional
    public PunchResponse review(@PathVariable UUID id, @RequestBody ReviewRequest request, HttpServletRequest httpRequest) {
        roleGuard.requireManager();
        PunchRecord record = punchRecordRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Punch record not found: " + id));
        User actor = userRepository.findById(currentUserService.requireCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        return punchService.toResponse(anomalyReviewService.review(record, actor, request.note(), httpRequest));
    }

    public record ReviewRequest(@NotBlank String note) {
    }
}
