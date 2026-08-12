package com.manpower.common.approval;

import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;

/**
 * Dependency-inversion point between approvals and the modules that own approvable
 * targets (attendance's PunchCorrectionRequest; leave's LeaveRequest/OvertimeRequest,
 * Phase B6). {@code approvals.ApprovalService} depends only on this interface and
 * discovers implementations via Spring's automatic {@code List<ApprovalTargetHandler>}
 * injection; attendance/leave provide the implementations as ordinary {@code @Service}
 * beans. Neither side has a compile-time dependency on the other.
 *
 * This isn't about the "3 fixed types" argument from the original Approvable javadoc
 * (Phase B0/B4) -- with exactly 3 known implementers, a plain if/else dispatch would
 * normally be simpler than a Strategy interface. The real reason is that approvals
 * (Phase B5) is built before leave (Phase B6) exists, so ApprovalService cannot have a
 * compile-time dependency on LeaveService/OvertimeService without creating a circular
 * package dependency (leave needs to call ApprovalService.startApprovalFlow(); if
 * ApprovalService also needed to call back into leave's services directly, neither
 * package could compile without the other already existing).
 */
public interface ApprovalTargetHandler {

    ApprovalTargetType targetType();

    Approvable load(UUID targetId);

    void onApproved(UUID targetId, UUID actorId, HttpServletRequest request);

    void onRejected(UUID targetId, UUID actorId);
}
