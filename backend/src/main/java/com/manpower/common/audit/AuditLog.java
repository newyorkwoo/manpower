package com.manpower.common.audit;

import com.manpower.common.entity.UuidEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Append-only audit trail row. Unlike {@code approvals.ApprovalFlow} (which points at
 * exactly 3 known target types), an audit log entry can describe a change to any
 * entity in the system, so the target is a loose (targetType, targetId) pair with NO
 * foreign key constraint -- mirrors the Django project's GenericForeignKey, which also
 * carried no DB-level FK, precisely so the audit trail survives deletion of the row it
 * describes.
 */
@Getter
@NoArgsConstructor
@Entity
@Table(name = "audit_auditlog")
public class AuditLog extends UuidEntity {

    @Column(nullable = false)
    private OffsetDateTime timestamp;

    @Column(name = "actor_id")
    private UUID actorId;

    @Column(name = "action_type", nullable = false, length = 32)
    private String actionType;

    @Column(name = "target_type", nullable = false, length = 64)
    private String targetType;

    @Column(name = "target_id", nullable = false)
    private UUID targetId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "old_value")
    private Map<String, Object> oldValue;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "new_value")
    private Map<String, Object> newValue;

    @Column(nullable = false)
    private String reason = "";

    @Column(name = "ip_address")
    private String ipAddress;

    @Column(name = "user_agent", nullable = false)
    private String userAgent = "";

    AuditLog(UUID actorId, String actionType, String targetType, UUID targetId,
             Map<String, Object> oldValue, Map<String, Object> newValue,
             String reason, String ipAddress, String userAgent) {
        this.timestamp = OffsetDateTime.now();
        this.actorId = actorId;
        this.actionType = actionType;
        this.targetType = targetType;
        this.targetId = targetId;
        this.oldValue = oldValue;
        this.newValue = newValue;
        this.reason = reason == null ? "" : reason;
        this.ipAddress = ipAddress;
        this.userAgent = userAgent == null ? "" : userAgent;
    }
}
