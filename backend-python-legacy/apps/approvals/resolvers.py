from apps.approvals.models import ApproverDelegation


class ApprovalResolutionError(Exception):
    """找不到可簽核的核准人時拋出，由呼叫端轉換為使用者看得懂的錯誤訊息。"""


def _resolve_department_manager(department):
    """回傳 department 主管的登入帳號；沒有主管或主管沒有登入帳號則回傳 None。"""
    manager_employee = department.manager if department else None
    if manager_employee is None or manager_employee.user_id is None:
        return None
    return manager_employee.user


def resolve_department_manager_approver(employee):
    approver = _resolve_department_manager(employee.department)
    if approver is None:
        raise ApprovalResolutionError("找不到可簽核的部門主管，請聯繫系統管理者。")
    return approver


def resolve_active_delegate(approver_user, as_of=None):
    delegation = ApproverDelegation.objects.active(as_of=as_of).filter(delegator=approver_user).first()
    return delegation.delegate if delegation else None


def resolve_escalation_chain(employee, max_levels=1):
    """從員工所屬部門開始，沿 Department.parent 向上走訪，依序解析每一層的部門
    主管，最多取 max_levels 層，每一層都套用現有的代理人解析規則。

    第一層（員工直屬部門主管）完全無法解析時，視為整體失敗（沒有任何人可以
    簽核，維持過去單步簽核版本的行為）。第二層以後若主管缺席、沒有登入帳號，
    或與前一層是同一人（避免同一人重複簽核自己已經簽過的步驟、或部門互相
    循環參照時無限迴圈），則提前結束鏈——這不算錯誤，只是鏈的實際長度比
    max_levels 短（例如組織架構本身沒有那麼多層）。

    回傳 [(實際核准人, 若為代理人簽核則為原核准人否則為 None), ...]，
    依 step_order 對應的順序排列。
    """
    chain = []
    department = employee.department
    seen_manager_ids = set()

    while department is not None and len(chain) < max_levels:
        manager = _resolve_department_manager(department)
        if manager is None or manager.id in seen_manager_ids:
            break
        seen_manager_ids.add(manager.id)

        delegate = resolve_active_delegate(manager)
        actual_approver = delegate or manager
        chain.append((actual_approver, manager if delegate else None))
        department = department.parent

    if not chain:
        raise ApprovalResolutionError("找不到可簽核的部門主管，請聯繫系統管理者。")

    return chain
