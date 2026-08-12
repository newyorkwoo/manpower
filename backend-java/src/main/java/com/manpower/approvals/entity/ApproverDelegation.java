package com.manpower.approvals.entity;

import com.manpower.accounts.entity.User;
import com.manpower.common.entity.EffectiveDateEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "approvals_approverdelegation")
public class ApproverDelegation extends EffectiveDateEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "delegator_id", nullable = false)
    private User delegator;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "delegate_id", nullable = false)
    private User delegate;

    @Column(nullable = false)
    private String reason = "";

    public ApproverDelegation(User delegator, User delegate) {
        this.delegator = delegator;
        this.delegate = delegate;
    }
}
