package com.manpower.common.audit;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Single write entry point for the audit trail. Every state-changing service method
 * that needs an audit record calls this -- there is exactly one way to write AuditLog
 * rows, mirroring the Django project's {@code record_audit_event}.
 */
@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public AuditLog record(UUID actorId, ActionType actionType, String targetType, UUID targetId,
                            Map<String, Object> oldValue, Map<String, Object> newValue,
                            String reason, HttpServletRequest request) {
        AuditLog log = new AuditLog(
                actorId,
                actionType.name(),
                targetType,
                targetId,
                oldValue,
                newValue,
                reason,
                request == null ? null : extractClientIp(request),
                request == null ? null : request.getHeader("User-Agent"));
        return auditLogRepository.save(log);
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return forwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
