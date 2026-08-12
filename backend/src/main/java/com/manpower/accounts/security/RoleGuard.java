package com.manpower.accounts.security;

import com.manpower.accounts.service.ScopeResolutionService;
import java.time.LocalDate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Explicit, DB-fresh role gate for admin/manager-only endpoints -- deliberately NOT
 * based on the roles embedded in the JWT access token. Those claims are a snapshot
 * taken at login and are fine for the punch endpoint's filter (which only needs "is
 * this a valid authenticated user", checked on a hot, high-volume path), but a role
 * revoked mid-token-lifetime must stop granting admin/manager access immediately on
 * these much lower-frequency endpoints, matching the Django project's behavior of
 * re-querying RoleAssignment on every permission check.
 */
@Component
public class RoleGuard {

    private final ScopeResolutionService scopeResolutionService;
    private final CurrentUserService currentUserService;

    public RoleGuard(ScopeResolutionService scopeResolutionService, CurrentUserService currentUserService) {
        this.scopeResolutionService = scopeResolutionService;
        this.currentUserService = currentUserService;
    }

    public void requireAdmin() {
        if (!scopeResolutionService.isAdmin(currentUserService.requireCurrentUserId(), LocalDate.now())) {
            throw new AccessDeniedException("Admin role required");
        }
    }

    public void requireManager() {
        if (!scopeResolutionService.isManager(currentUserService.requireCurrentUserId(), LocalDate.now())) {
            throw new AccessDeniedException("Manager role required");
        }
    }
}
