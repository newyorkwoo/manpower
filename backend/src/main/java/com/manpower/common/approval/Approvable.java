package com.manpower.common.approval;

import java.util.UUID;

/**
 * Data contract every approval-flow target implements (LeaveRequest, OvertimeRequest,
 * PunchCorrectionRequest) -- mirrors the Django project's {@code typing.Protocol} of
 * the same name, MINUS the {@code on_approved}/{@code on_rejected} callback methods.
 *
 * Django could put those callbacks directly on the model because Python's duck typing
 * lets a model method import and call a service function inline (see the Django
 * project's {@code PunchCorrectionRequest.on_approved}, which does a local import of
 * {@code apps.attendance.services.apply_correction} purely to dodge a circular
 * import). A JPA entity taking a hard compile-time dependency on a Spring-managed
 * service would break the "entities are plain persistence objects" rule this codebase
 * holds everywhere else (see UuidEntity, AuditLog, Employee).
 *
 * Instead, {@code approvals.ApprovalService} (Phase B5) dispatches through
 * {@link ApprovalTargetHandler}, implemented by each owning module (attendance, leave)
 * as an ordinary Spring bean. This is Approvable's pure-data half of that split: a
 * handler's {@code load(UUID)} returns an Approvable so the escalation logic can read
 * {@code employeeId}/{@code approvalLevelsRequired} without knowing the concrete type.
 */
public interface Approvable {

    UUID getEmployeeId();

    /** How many escalation levels this request type requires (see EscalationResolver). */
    int getApprovalLevelsRequired();

    String getApprovalSummary();
}
