package com.manpower.common.audit;

import com.manpower.accounts.security.RoleGuard;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Admin-only, read-only audit trail viewer -- backs Phase F7's admin section, replacing Django Admin's AuditLog list view. */
@RestController
@RequestMapping("/api/audit-logs")
public class AuditLogController {

    private final AuditLogRepository auditLogRepository;
    private final RoleGuard roleGuard;

    public AuditLogController(AuditLogRepository auditLogRepository, RoleGuard roleGuard) {
        this.auditLogRepository = auditLogRepository;
        this.roleGuard = roleGuard;
    }

    @GetMapping
    public Page<AuditLogResponse> list(@PageableDefault(sort = "timestamp", direction = Sort.Direction.DESC) Pageable pageable) {
        roleGuard.requireAdmin();
        return auditLogRepository.findAll(pageable).map(AuditLogController::toResponse);
    }

    private static AuditLogResponse toResponse(AuditLog log) {
        return new AuditLogResponse(
                log.getId(), log.getTimestamp(), log.getActorId(), log.getActionType(), log.getTargetType(),
                log.getTargetId(), log.getOldValue(), log.getNewValue(), log.getReason(), log.getIpAddress());
    }
}
