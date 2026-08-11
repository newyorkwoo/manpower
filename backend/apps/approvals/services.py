from django.contrib.contenttypes.models import ContentType

from apps.approvals.models import ApprovalFlow, ApprovalStep
from apps.approvals.resolvers import resolve_active_delegate, resolve_department_manager_approver


def start_approval_flow(requester, target):
    """為 target（LeaveRequest / OvertimeRequest 等）建立簽核流程並指派第一位核准人。
    target 只需要有 .employee 屬性即可，approvals app 不需要認識具體的請求類型。"""
    approver = resolve_department_manager_approver(target.employee)
    delegate = resolve_active_delegate(approver)
    actual_approver = delegate or approver

    flow = ApprovalFlow.objects.create(
        content_type=ContentType.objects.get_for_model(target),
        object_id=target.pk,
        submitted_by=requester,
    )
    ApprovalStep.objects.create(
        approval_flow=flow,
        step_order=1,
        approver=actual_approver,
        delegated_from=approver if delegate else None,
    )
    return flow
