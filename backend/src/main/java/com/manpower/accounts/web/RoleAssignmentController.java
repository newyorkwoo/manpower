package com.manpower.accounts.web;

import com.manpower.accounts.dto.RoleAssignmentRequest;
import com.manpower.accounts.dto.RoleAssignmentResponse;
import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.accounts.security.CurrentUserService;
import com.manpower.accounts.security.RoleGuard;
import com.manpower.accounts.service.RoleAssignmentService;
import com.manpower.common.exception.ResourceNotFoundException;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Admin-only role assignment management -- backs the new admin section (Phase F7) that replaces Django Admin's RoleAssignment CRUD. */
@RestController
@RequestMapping("/api/role-assignments")
public class RoleAssignmentController {

    private final RoleAssignmentService roleAssignmentService;
    private final UserRepository userRepository;
    private final RoleGuard roleGuard;
    private final CurrentUserService currentUserService;

    public RoleAssignmentController(
            RoleAssignmentService roleAssignmentService, UserRepository userRepository,
            RoleGuard roleGuard, CurrentUserService currentUserService) {
        this.roleAssignmentService = roleAssignmentService;
        this.userRepository = userRepository;
        this.roleGuard = roleGuard;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/by-user/{userId}")
    public List<RoleAssignmentResponse> listForUser(@PathVariable UUID userId) {
        roleGuard.requireAdmin();
        return roleAssignmentService.listForUser(userId);
    }

    /** Admin management UI knows the employee number, not the internal user id -- resolves one lookup then delegates. */
    @GetMapping
    public List<RoleAssignmentResponse> listByEmployeeNo(@RequestParam String employeeNo) {
        roleGuard.requireAdmin();
        User user = userRepository.findByEmployeeNo(employeeNo)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + employeeNo));
        return roleAssignmentService.listForUser(user.getId());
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
