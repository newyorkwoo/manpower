package com.manpower.common.audit;

import com.manpower.accounts.entity.User;
import com.manpower.accounts.repository.UserRepository;
import com.manpower.accounts.security.RoleGuard;
import com.manpower.employees.entity.Employee;
import com.manpower.employees.repository.EmployeeRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Admin-only, read-only audit trail viewer -- backs Phase F7's admin section, replacing Django Admin's AuditLog list view. */
@RestController
@RequestMapping("/api/audit-logs")
public class AuditLogController {

    private final AuditLogRepository auditLogRepository;
    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final RoleGuard roleGuard;

    public AuditLogController(
            AuditLogRepository auditLogRepository,
            EmployeeRepository employeeRepository,
            UserRepository userRepository,
            RoleGuard roleGuard) {
        this.auditLogRepository = auditLogRepository;
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.roleGuard = roleGuard;
    }

    @GetMapping
    @Transactional(readOnly = true)
    public Page<AuditLogResponse> list(@PageableDefault(sort = "timestamp", direction = Sort.Direction.DESC) Pageable pageable) {
        roleGuard.requireAdmin();
        Page<AuditLog> page = auditLogRepository.findAll(pageable);
        Map<UUID, String> actorNames = resolveActorNames(page.getContent());
        return page.map(log -> toResponse(log, actorNames));
    }

    /**
     * actorId is a plain UUID with no FK (see AuditLog's javadoc), so the name has to
     * be resolved here rather than joined in SQL -- batched per page (two queries) to
     * avoid one lookup per row. Falls back from employee name to the login-only
     * employeeNo (accounts can exist before HR links an Employee record, per User's
     * own javadoc), and finally to null if actorId itself is null (no authenticated
     * caller, e.g. a scheduled job).
     */
    private Map<UUID, String> resolveActorNames(List<AuditLog> logs) {
        List<UUID> actorIds = logs.stream().map(AuditLog::getActorId).filter(Objects::nonNull).distinct().toList();
        if (actorIds.isEmpty()) {
            return Map.of();
        }
        Map<UUID, String> names = new HashMap<>();
        for (User user : userRepository.findAllById(actorIds)) {
            names.put(user.getId(), user.getEmployeeNo());
        }
        for (Employee employee : employeeRepository.findByUserIdIn(actorIds)) {
            names.put(employee.getUser().getId(), employee.getName() + "（" + employee.getEmployeeNo() + "）");
        }
        return names;
    }

    private static AuditLogResponse toResponse(AuditLog log, Map<UUID, String> actorNames) {
        return new AuditLogResponse(
                log.getId(), log.getTimestamp(), log.getActorId(), actorNames.get(log.getActorId()), log.getActionType(),
                log.getTargetType(), log.getTargetId(), log.getOldValue(), log.getNewValue(), log.getReason(), log.getIpAddress());
    }
}
