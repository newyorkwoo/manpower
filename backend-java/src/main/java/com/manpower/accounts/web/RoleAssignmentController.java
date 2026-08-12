package com.manpower.accounts.web;

import com.manpower.accounts.dto.RoleAssignmentRequest;
import com.manpower.accounts.dto.RoleAssignmentResponse;
import com.manpower.accounts.security.CurrentUserService;
import com.manpower.accounts.security.RoleGuard;
import com.manpower.accounts.service.RoleAssignmentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Admin-only role assignment management -- backs the new admin section (Phase F7) that replaces Django Admin's RoleAssignment CRUD. */
@RestController
@RequestMapping("/api/role-assignments")
public class RoleAssignmentController {

    private final RoleAssignmentService roleAssignmentService;
    private final RoleGuard roleGuard;
    private final CurrentUserService currentUserService;

    public RoleAssignmentController(
            RoleAssignmentService roleAssignmentService, RoleGuard roleGuard, CurrentUserService currentUserService) {
        this.roleAssignmentService = roleAssignmentService;
        this.roleGuard = roleGuard;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/by-user/{userId}")
    public List<RoleAssignmentResponse> listForUser(@PathVariable UUID userId) {
        roleGuard.requireAdmin();
        return roleAssignmentService.listForUser(userId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RoleAssignmentResponse create(@Valid @RequestBody RoleAssignmentRequest request, HttpServletRequest httpRequest) {
        roleGuard.requireAdmin();
        return roleAssignmentService.create(currentUserService.requireCurrentUserId(), request, httpRequest);
    }

    @DeleteMapping("/{assignmentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable UUID assignmentId, HttpServletRequest httpRequest) {
        roleGuard.requireAdmin();
        roleAssignmentService.revoke(currentUserService.requireCurrentUserId(), assignmentId, httpRequest);
    }
}
