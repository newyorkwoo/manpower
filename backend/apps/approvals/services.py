"""寫入端：簽核流程的建立與狀態推進。

`advance_approval_flow` 過去是 `approvals/views.py` 的 `ApprovalStepViewSet._act()`，
且寫死「單步結束即整個流程結束」；現在是真正依 step_order 序列推進的狀態機，
支援多層升級簽核（部門主管 → 更高層主管）。
"""

from __future__ import annotations

from django.contrib.contenttypes.models import ContentType
from django.db import transaction
from django.utils import timezone

from apps.approvals.models import ApprovalFlow, ApprovalStatus, ApprovalStep, ApprovalStepStatus
from apps.approvals.resolvers import resolve_escalation_chain
from apps.common.protocols import Approvable


def start_approval_flow(requester, target):
    """為 target（LeaveRequest / OvertimeRequest / PunchCorrectionRequest 等）建立
    簽核流程：依 target.approval_levels_required 解析升級鏈，只建立第一步——
    後續步驟由 advance_approval_flow 在前一步核准時才建立。target 只需要滿足
    Approvable 介面即可，approvals app 不需要認識具體的請求類型。"""
    assert isinstance(target, Approvable), f"{type(target).__name__} 不符合 Approvable 介面"

    chain = resolve_escalation_chain(target.employee, max_levels=target.approval_levels_required)
    first_approver, first_delegated_from = chain[0]

    flow = ApprovalFlow.objects.create(
        content_type=ContentType.objects.get_for_model(target),
        object_id=target.pk,
        submitted_by=requester,
    )
    ApprovalStep.objects.create(
        approval_flow=flow,
        step_order=1,
        approver=first_approver,
        delegated_from=first_delegated_from,
    )
    return flow


def advance_approval_flow(*, step, approved, actor, comment=""):
    """推進單一簽核步驟。駁回：直接落定 ApprovalFlow 為 REJECTED 並呼叫
    target.on_rejected()。核准：若還沒達到 target.approval_levels_required
    層，重新解析升級鏈、建立下一步，ApprovalFlow 維持 PENDING；已達最後一層
    （或組織架構的實際層數不足以再升一級）才真正落定為 APPROVED 並呼叫
    target.on_approved()。

    重新解析升級鏈（而非在流程建立當下就把整條鏈存起來）是刻意的：與這個
    codebase 其餘「生效狀態一律查詢時計算」的慣例一致（見 EffectiveDateModel），
    反映的是核准當下最新的組織架構，而非申請送出當時的舊資料。

    整段包在 transaction.atomic() 內：target.on_approved()（例如 LeaveRequest
    的餘額充足性檢查）可能拋出業務規則例外，如果 step/flow 的狀態已經寫入但
    target 本身核准失敗，會留下「簽核步驟顯示已核准，但實際申請仍是審核中」
    的不一致狀態，而且該步驟已耗用、無法重試——過去 on_approved() 從不拋例外
    所以沒發生過，但現在有真正會失敗的業務規則，這個順序問題必須處理。
    """
    with transaction.atomic():
        step.status = ApprovalStepStatus.APPROVED if approved else ApprovalStepStatus.REJECTED
        step.acted_at = timezone.now()
        step.comment = comment
        step.save(update_fields=["status", "acted_at", "comment"])

        flow = step.approval_flow
        target = flow.target
        assert isinstance(target, Approvable), f"{type(target).__name__} 不符合 Approvable 介面"

        if not approved:
            flow.status = ApprovalStatus.REJECTED
            flow.save(update_fields=["status"])
            target.on_rejected(actor=actor)
            return step

        required_levels = target.approval_levels_required
        if step.step_order < required_levels:
            chain = resolve_escalation_chain(target.employee, max_levels=step.step_order + 1)
            if len(chain) > step.step_order:
                next_approver, next_delegated_from = chain[step.step_order]
                ApprovalStep.objects.create(
                    approval_flow=flow,
                    step_order=step.step_order + 1,
                    approver=next_approver,
                    delegated_from=next_delegated_from,
                )
                return step
            # 組織架構的實際層數不足以再升一級（例如已經到頂層部門），
            # 即使 required_levels 設定得比實際組織階層還高，也視為已達最後一層。

        flow.status = ApprovalStatus.APPROVED
        flow.save(update_fields=["status"])
        target.on_approved(actor=actor)
        return step
