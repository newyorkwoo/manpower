package com.manpower.common.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * {@code createdBy}/{@code updatedBy} are plain UUID columns, not a {@code @ManyToOne}
 * to {@code accounts.entity.User} -- same reasoning as {@code RoleAssignment}'s
 * legalEntityId/departmentId: this base class is extended by ~20 entities across every
 * module, so giving it a compile-time dependency on the accounts module (which itself
 * extends this class, via {@code User extends TimestampedEntity}) would be a real
 * circular module dependency, not just an inconvenience. Resolve the UUID to a name at
 * the read/DTO layer where needed (see {@code AuditLogController}).
 */
@Getter
@EntityListeners(AuditingEntityListener.class)
@MappedSuperclass
public abstract class TimestampedEntity extends UuidEntity {

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @CreatedBy
    @Column(name = "created_by_id", updatable = false)
    private UUID createdBy;

    @LastModifiedBy
    @Column(name = "updated_by_id")
    private UUID updatedBy;

    @PrePersist
    void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
