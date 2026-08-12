package com.manpower.approvals.dto;

import com.manpower.approvals.entity.ApprovalStepStatus;
import com.manpower.common.approval.ApprovalTargetType;
import java.time.OffsetDateTime;
import java.util.UUID;

public record ApprovalStepResponse(
        UUID id,
        UUID approvalFlowId,
        ApprovalTargetType targetType,
        UUID targetId,
        String targetSummary,
        int stepOrder,
        UUID approverId,
        UUID delegatedFromId,
        ApprovalStepStatus status,
        OffsetDateTime actedAt,
        String comment) {
}
