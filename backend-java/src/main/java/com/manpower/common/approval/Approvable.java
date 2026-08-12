package com.manpower.common.approval;

import java.util.UUID;

/**
 * Contract every approval-flow target implements (LeaveRequest, OvertimeRequest,
 * PunchCorrectionRequest). Mirrors the Django project's {@code typing.Protocol} of the
 * same name.
 *
 * The actor is passed as a {@code UUID} rather than a full User entity so this
 * interface -- part of the shared kernel -- has no dependency on the accounts package;
 * implementations that need the full actor row load it themselves.
 */
public interface Approvable {

    UUID getEmployeeId();

    /** How many escalation levels this request type requires (see EscalationResolver). */
    int getApprovalLevelsRequired();

    String getApprovalSummary();

    /** Called once, when the final required approval level has signed off. */
    void onApproved(UUID actorId);

    /** Called once, when any level in the chain rejects. */
    void onRejected(UUID actorId);
}
