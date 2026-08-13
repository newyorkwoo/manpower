package com.manpower.accounts.security;

import java.util.Optional;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class CurrentUserService {

    public UUID requireCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new AccessDeniedException("Not authenticated");
        }
        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException e) {
            throw new AccessDeniedException("Invalid authentication principal");
        }
    }

    /** Non-throwing variant for contexts with no guaranteed request/auth (e.g. AuditorAware, called for every entity write including scheduled-job writes outside any HTTP request). */
    public Optional<UUID> currentUserId() {
        try {
            return Optional.of(requireCurrentUserId());
        } catch (AccessDeniedException e) {
            return Optional.empty();
        }
    }
}
