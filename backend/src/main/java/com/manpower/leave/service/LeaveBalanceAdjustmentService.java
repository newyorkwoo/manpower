package com.manpower.leave.service;

import com.manpower.common.audit.ActionType;
import com.manpower.common.audit.AuditService;
import com.manpower.leave.entity.LeaveBalance;
import com.manpower.leave.repository.LeaveBalanceRepository;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manual balance adjustment (not approval-triggered) -- backs Phase F7's admin section, replacing Django Admin's direct-edit-with-AuditedAdminMixin path. */
@Service
public class LeaveBalanceAdjustmentService {

    private final LeaveBalanceRepository leaveBalanceRepository;
    private final AuditService auditService;

    public LeaveBalanceAdjustmentService(LeaveBalanceRepository leaveBalanceRepository, AuditService auditService) {
        this.leaveBalanceRepository = leaveBalanceRepository;
        this.auditService = auditService;
    }

    @Transactional
    public LeaveBalance adjust(LeaveBalance balance, BigDecimal grantedDays, BigDecimal usedDays, UUID actorId, String reason, HttpServletRequest httpRequest) {
        var before = Map.<String, Object>of(
                "grantedDays", balance.getGrantedDays().toString(), "usedDays", balance.getUsedDays().toString());

        if (grantedDays != null) {
            balance.setGrantedDays(grantedDays);
        }
        if (usedDays != null) {
            balance.setUsedDays(usedDays);
        }
        balance = leaveBalanceRepository.save(balance);

        auditService.record(
                actorId, ActionType.LEAVE_BALANCE_ADJUSTMENT, "LeaveBalance", balance.getId(),
                before,
                Map.of("grantedDays", balance.getGrantedDays().toString(), "usedDays", balance.getUsedDays().toString()),
                reason, httpRequest);

        return balance;
    }
}
