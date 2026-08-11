from apps.approvals.models import ApproverDelegation


class ApprovalResolutionError(Exception):
    """找不到可簽核的核准人時拋出，由呼叫端轉換為使用者看得懂的錯誤訊息。"""


def resolve_department_manager_approver(employee):
    department = employee.department
    manager_employee = department.manager if department else None
    if manager_employee is None or manager_employee.user_id is None:
        raise ApprovalResolutionError("找不到可簽核的部門主管，請聯繫系統管理者。")
    return manager_employee.user


def resolve_active_delegate(approver_user, as_of=None):
    delegation = ApproverDelegation.objects.active(as_of=as_of).filter(delegator=approver_user).first()
    return delegation.delegate if delegation else None
