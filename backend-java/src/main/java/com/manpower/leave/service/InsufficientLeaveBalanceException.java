package com.manpower.leave.service;

import com.manpower.common.exception.DomainValidationException;
import java.math.BigDecimal;
import lombok.Getter;

/**
 * Approving would push used days past granted days. The Django project had NO such
 * check at all -- even with a matching LeaveBalance record, insufficient balance was
 * approved anyway; this is the gap the rewrite plan explicitly called out to close.
 * Extends DomainValidationException so approvals.ApprovalService's advanceApprovalFlow
 * converts it to a 400 without needing to know this concrete type.
 */
@Getter
public class InsufficientLeaveBalanceException extends DomainValidationException {

    private final BigDecimal remainingDays;
    private final BigDecimal requestedDays;

    public InsufficientLeaveBalanceException(BigDecimal remainingDays, BigDecimal requestedDays) {
        super("餘額不足：剩餘 %s 天，申請 %s 天。".formatted(remainingDays, requestedDays));
        this.remainingDays = remainingDays;
        this.requestedDays = requestedDays;
    }
}
