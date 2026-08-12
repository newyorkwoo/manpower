package com.manpower.common.audit;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    long countByTimestampBefore(OffsetDateTime cutoff);

    /** @Transactional directly on the method: RetentionPurgeService calls this outside any transaction of its own, and @Modifying queries require an active one. */
    @Transactional
    @Modifying
    @Query("DELETE FROM AuditLog a WHERE a.timestamp < :cutoff")
    long deleteByTimestampBefore(@Param("cutoff") OffsetDateTime cutoff);
}
