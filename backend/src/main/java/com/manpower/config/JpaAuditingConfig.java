package com.manpower.config;

import com.manpower.accounts.security.CurrentUserService;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Backs {@code createdBy}/{@code updatedBy} on {@link com.manpower.common.entity.TimestampedEntity}
 * (every entity in the app): every JPA write automatically stamps the acting user,
 * not just the ~11 sensitive operations {@code common.audit.AuditService} covers.
 * {@link AuditorAware} returns empty (leaving the column null) for writes with no
 * authenticated caller -- scheduled jobs (AnnualLeaveSyncService, RetentionPurgeService)
 * run outside any HTTP request, so there is never a "who" for those.
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorProvider")
public class JpaAuditingConfig {

    @Bean
    public AuditorAware<UUID> auditorProvider(CurrentUserService currentUserService) {
        return currentUserService::currentUserId;
    }
}
