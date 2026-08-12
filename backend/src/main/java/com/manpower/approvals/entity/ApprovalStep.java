package com.manpower.approvals.entity;

import com.manpower.accounts.entity.User;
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
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "approvals_approvalstep")
public class ApprovalStep extends TimestampedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "approval_flow_id", nullable = false)
    private ApprovalFlow approvalFlow;

    @Column(name = "step_order", nullable = false)
    private int stepOrder = 1;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "approver_id", nullable = false)
    private User approver;

    /** Who SHOULD have signed this step, when {@link #approver} actually signed as their delegate -- kept for traceability. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "delegated_from_id")
    private User delegatedFrom;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private ApprovalStepStatus status = ApprovalStepStatus.PENDING;

    @Column(name = "acted_at")
    private OffsetDateTime actedAt;

    @Column(nullable = false)
    private String comment = "";

    public ApprovalStep(ApprovalFlow approvalFlow, int stepOrder, User approver, User delegatedFrom) {
        this.approvalFlow = approvalFlow;
        this.stepOrder = stepOrder;
        this.approver = approver;
        this.delegatedFrom = delegatedFrom;
    }
}
