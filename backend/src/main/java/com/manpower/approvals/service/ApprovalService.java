package com.manpower.approvals.service;

import com.manpower.accounts.entity.User;
import com.manpower.approvals.entity.ApprovalFlow;
import com.manpower.approvals.entity.ApprovalStatus;
import com.manpower.approvals.entity.ApprovalStep;
import com.manpower.approvals.entity.ApprovalStepStatus;
import com.manpower.approvals.repository.ApprovalFlowRepository;
import com.manpower.approvals.repository.ApprovalStepRepository;
import com.manpower.common.approval.Approvable;
import com.manpower.common.approval.ApprovalTargetHandler;
import com.manpower.common.approval.ApprovalTargetType;
import com.manpower.common.exception.DomainValidationException;
import com.manpower.common.exception.ResourceNotFoundException;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.time.OffsetDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The multi-step escalation state machine -- genuinely builds and advances a chain of
 * ApprovalSteps (department manager -> higher-level manager -> ...), not a
 * vestigial single-step engine. Mirrors the Django project's services.py exactly,
 * including its most important correctness fix: on_approved() (here,
 * ApprovalTargetHandler.onApproved) can throw a business-rule exception (e.g.
 * insufficient leave balance, Phase B6), and this whole method is wrapped in a single
 * @Transactional so a mid-flow failure never leaves "step shows approved, but the
 * underlying request is still pending" with no way to retry.
 */
@Service
public class ApprovalService {

    private final ApprovalFlowRepository approvalFlowRepository;
    private final ApprovalStepRepository approvalStepRepository;
    private final EmployeeRepository employeeRepository;
    private final EscalationResolver escalationResolver;
    private final Map<ApprovalTargetType, ApprovalTargetHandler> handlers;

    public ApprovalService(
            ApprovalFlowRepository approvalFlowRepository,
            ApprovalStepRepository approvalStepRepository,
            EmployeeRepository employeeRepository,
            EscalationResolver escalationResolver,
            List<ApprovalTargetHandler> handlerBeans) {
        this.approvalFlowRepository = approvalFlowRepository;
        this.approvalStepRepository = approvalStepRepository;
        this.employeeRepository = employeeRepository;
        this.escalationResolver = escalationResolver;
        this.handlers = new EnumMap<>(ApprovalTargetType.class);
        for (ApprovalTargetHandler handler : handlerBeans) {
            handlers.put(handler.targetType(), handler);
        }
    }

    @Transactional
    public ApprovalFlow startApprovalFlow(User requester, ApprovalTargetType type, UUID targetId, Approvable target) {
        Employee employee = employeeRepository.findById(target.getEmployeeId())
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + target.getEmployeeId()));

        var chain = escalationResolver.resolveEscalationChain(employee, target.getApprovalLevelsRequired());
        var first = chain.get(0);

        ApprovalFlow flow = approvalFlowRepository.save(ApprovalFlow.forTarget(requester, type, targetId));
        approvalStepRepository.save(new ApprovalStep(flow, 1, first.approver(), first.delegatedFrom()));
        return flow;
    }

    @Transactional
    public ApprovalStep advanceApprovalFlow(ApprovalStep step, boolean approved, User actor, String comment, HttpServletRequest request) {
        step.setStatus(approved ? ApprovalStepStatus.APPROVED : ApprovalStepStatus.REJECTED);
        step.setActedAt(OffsetDateTime.now());
        step.setComment(comment == null ? "" : comment);
        approvalStepRepository.save(step);

        ApprovalFlow flow = step.getApprovalFlow();
        ApprovalTargetType type = flow.targetType();
        UUID targetId = flow.targetId();
        ApprovalTargetHandler handler = handlers.get(type);
        if (handler == null) {
            throw new IllegalStateException("No ApprovalTargetHandler registered for " + type);
        }

        if (!approved) {
            flow.setStatus(ApprovalStatus.REJECTED);
            approvalFlowRepository.save(flow);
            handler.onRejected(targetId, actor.getId());
            return step;
        }

        Approvable target = handler.load(targetId);
        int requiredLevels = target.getApprovalLevelsRequired();

        if (step.getStepOrder() < requiredLevels) {
            Employee employee = employeeRepository.findById(target.getEmployeeId())
                    .orElseThrow(() -> new ResourceNotFoundException("Employee not found: " + target.getEmployeeId()));
            var chain = escalationResolver.resolveEscalationChain(employee, step.getStepOrder() + 1);
            if (chain.size() > step.getStepOrder()) {
                var next = chain.get(step.getStepOrder());
                approvalStepRepository.save(new ApprovalStep(flow, step.getStepOrder() + 1, next.approver(), next.delegatedFrom()));
                return step;
            }
            // Org chart doesn't actually go deeper than this -- treat as the final level
            // even if requiredLevels was configured higher than the real hierarchy.
        }

        flow.setStatus(ApprovalStatus.APPROVED);
        approvalFlowRepository.save(flow);
        handler.onApproved(targetId, actor.getId(), request);
        return step;
    }

    /** Used by ApprovalStepController to build a human-readable summary for the approval queue UI. */
    public Approvable loadTarget(ApprovalFlow flow) {
        ApprovalTargetHandler handler = handlers.get(flow.targetType());
        if (handler == null) {
            throw new IllegalStateException("No ApprovalTargetHandler registered for " + flow.targetType());
        }
        return handler.load(flow.targetId());
    }

    /** Shared by the approve/reject endpoints -- see ApprovalStepController. */
    public void guardCanAct(ApprovalStep step, User actor) {
        if (!step.getApprover().getId().equals(actor.getId())) {
            throw new AccessDeniedException("您不是此簽核步驟的核准人。");
        }
        if (step.getStatus() != ApprovalStepStatus.PENDING) {
            throw new DomainValidationException("此步驟已處理過，無法重複操作。");
        }
    }
}
