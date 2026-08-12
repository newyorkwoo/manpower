package com.manpower.approvals.entity;

import com.manpower.accounts.entity.User;
import com.manpower.common.approval.ApprovalTargetType;
import com.manpower.common.entity.TimestampedEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Replaces the Django project's GenericForeignKey (content_type + object_id) with 3
 * typed nullable FK columns + an XOR check constraint (approvals_approvalflow_target_xor,
 * V1__baseline.sql) -- the same pattern this schema already uses elsewhere (e.g.
 * accounts_roleassignment's scope columns). Columns hold plain UUIDs, not JPA
 * {@code @ManyToOne} relations: approvals (Phase B5) is built before leave (Phase B6)
 * exists, so it can't have a compile-time reference to LeaveRequest/OvertimeRequest --
 * consistent with keeping punchCorrectionRequestId a plain UUID too, rather than a real
 * FK for that one target type and raw UUIDs for the other two.
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "approvals_approvalflow")
public class ApprovalFlow extends TimestampedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submitted_by_id", nullable = false)
    private User submittedBy;

    @Column(name = "submitted_at", nullable = false)
    private OffsetDateTime submittedAt = OffsetDateTime.now();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ApprovalStatus status = ApprovalStatus.PENDING;

    @Column(name = "leave_request_id")
    private UUID leaveRequestId;

    @Column(name = "overtime_request_id")
    private UUID overtimeRequestId;

    @Column(name = "punch_correction_request_id")
    private UUID punchCorrectionRequestId;

    private ApprovalFlow(User submittedBy, UUID leaveRequestId, UUID overtimeRequestId, UUID punchCorrectionRequestId) {
        this.submittedBy = submittedBy;
        this.leaveRequestId = leaveRequestId;
        this.overtimeRequestId = overtimeRequestId;
        this.punchCorrectionRequestId = punchCorrectionRequestId;
    }

    public static ApprovalFlow forTarget(User submittedBy, ApprovalTargetType type, UUID targetId) {
        return switch (type) {
            case LEAVE_REQUEST -> new ApprovalFlow(submittedBy, targetId, null, null);
            case OVERTIME_REQUEST -> new ApprovalFlow(submittedBy, null, targetId, null);
            case PUNCH_CORRECTION_REQUEST -> new ApprovalFlow(submittedBy, null, null, targetId);
        };
    }

    public ApprovalTargetType targetType() {
        if (leaveRequestId != null) {
            return ApprovalTargetType.LEAVE_REQUEST;
        }
        if (overtimeRequestId != null) {
            return ApprovalTargetType.OVERTIME_REQUEST;
        }
        if (punchCorrectionRequestId != null) {
            return ApprovalTargetType.PUNCH_CORRECTION_REQUEST;
        }
        throw new IllegalStateException("ApprovalFlow " + getId() + " has no target set");
    }

    public UUID targetId() {
        return switch (targetType()) {
            case LEAVE_REQUEST -> leaveRequestId;
            case OVERTIME_REQUEST -> overtimeRequestId;
            case PUNCH_CORRECTION_REQUEST -> punchCorrectionRequestId;
        };
    }
}
