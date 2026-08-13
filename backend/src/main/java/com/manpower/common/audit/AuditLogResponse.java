package com.manpower.common.audit;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

public record AuditLogResponse(
        UUID id,
        OffsetDateTime timestamp,
        UUID actorId,
        String actorName,
        String actionType,
        String targetType,
        UUID targetId,
        Map<String, Object> oldValue,
        Map<String, Object> newValue,
        String reason,
        String ipAddress) {
}
