package com.manpower.approvals.web;

import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.accounts.security.CurrentUserService;
import com.manpower.approvals.dto.ApprovalActionRequest;
import com.manpower.approvals.dto.ApprovalStepResponse;
import com.manpower.approvals.entity.ApprovalStep;
import com.manpower.approvals.repository.ApprovalStepRepository;
import com.manpower.approvals.service.ApprovalService;
import com.manpower.common.exception.ResourceNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.transaction.annotation.Transactional;

@RestController
@RequestMapping("/api/approval-steps")
public class ApprovalStepController {

    private final ApprovalStepRepository approvalStepRepository;
    private final ApprovalService approvalService;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;

    public ApprovalStepController(
            ApprovalStepRepository approvalStepRepository,
            ApprovalService approvalService,
            UserRepository userRepository,
            CurrentUserService currentUserService) {
        this.approvalStepRepository = approvalStepRepository;
        this.approvalService = approvalService;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<ApprovalStepResponse> list() {
        UUID userId = currentUserService.requireCurrentUserId();
        return approvalStepRepository.findForApproverOrDelegate(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @PostMapping("/{id}/approve")
    @Transactional
    public ApprovalStepResponse approve(@PathVariable UUID id, @RequestBody(required = false) ApprovalActionRequest request, HttpServletRequest httpRequest) {
        return act(id, true, request, httpRequest);
    }

    @PostMapping("/{id}/reject")
    @Transactional
    public ApprovalStepResponse reject(@PathVariable UUID id, @RequestBody(required = false) ApprovalActionRequest request, HttpServletRequest httpRequest) {
        return act(id, false, request, httpRequest);
    }

    private ApprovalStepResponse act(UUID id, boolean approved, ApprovalActionRequest request, HttpServletRequest httpRequest) {
        ApprovalStep step = approvalStepRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Approval step not found: " + id));
        User actor = userRepository.findById(currentUserService.requireCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        approvalService.guardCanAct(step, actor);
        String comment = request == null ? "" : request.comment();
        step = approvalService.advanceApprovalFlow(step, approved, actor, comment, httpRequest);
        return toResponse(step);
    }

    private ApprovalStepResponse toResponse(ApprovalStep step) {
        var flow = step.getApprovalFlow();
        var target = approvalService.loadTarget(flow);
        return new ApprovalStepResponse(
                step.getId(),
                flow.getId(),
                flow.targetType(),
                flow.targetId(),
                target.getApprovalSummary(),
                step.getStepOrder(),
                step.getApprover().getId(),
                step.getDelegatedFrom() == null ? null : step.getDelegatedFrom().getId(),
                step.getStatus(),
                step.getActedAt(),
                step.getComment());
    }
}
