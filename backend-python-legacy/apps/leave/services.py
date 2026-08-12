"""寫入端：請假/加班申請的核准/駁回、特休餘額同步與調整。

`sync_annual_leave_balances` 從 apps.compliance.leave_accrual 搬過來——那裡過去
需要 lazy import apps.leave.models 才能寫入 LeaveBalance（leave app 擁有的表），
是擁有權倒置。compliance 現在只保留公式（annual_leave_days_for_whole_years /
annual_leave_periods），實際「算出來之後要不要寫進資料庫、寫進誰的表」是
leave app 自己的決定，理當放在這裡。
"""

from __future__ import annotations

from decimal import Decimal

from django.db.models import F

from apps.common.exceptions import DomainValidationError
from apps.compliance.leave_accrual import annual_leave_periods
from apps.compliance.workdays import count_working_days
from apps.leave.models import LeaveBalance, LeaveRequestStatus, LeaveType

ANNUAL_LEAVE_TYPE_CODE = "ANNUAL"


class AnnualLeaveTypeNotConfigured(Exception):
    """尚未於假別主檔建立代碼為 ANNUAL 的特休假別。"""


class InsufficientLeaveBalance(DomainValidationError):
    """核准將導致已用天數超過核發天數。過去完全沒有這項檢查——即使找得到對應的
    LeaveBalance 紀錄，餘額不夠也照樣核准；這是 rewrite 計畫明確要補上的缺口。
    繼承 DomainValidationError，讓 apps.approvals.services.advance_approval_flow
    呼叫 target.on_approved() 時，即使不認識 LeaveRequest 具體類型，也能統一
    把這個錯誤轉換成 DRF ValidationError（見 approvals/views.py）。"""

    def __init__(self, *, remaining_days, requested_days):
        self.remaining_days = remaining_days
        self.requested_days = requested_days
        super().__init__(f"餘額不足：剩餘 {remaining_days} 天，申請 {requested_days} 天。")


def count_leave_days(start_date, end_date, legal_entity_id):
    """假期天數試算的唯一入口。過去 LeaveRequest.save()、LeaveRequestSerializer.
    validate()、LeaveRequestViewSet.calculate_days 三處各自直接 import
    apps.compliance.workdays.count_working_days——現在全部改呼叫這裡，只有
    leave app 自己（透過這個函式）需要知道天數計算的實作放在 compliance app。"""
    return count_working_days(start_date, end_date, legal_entity_id)


def find_current_balance(*, employee, leave_type, as_of):
    return LeaveBalance.objects.filter(
        employee=employee, leave_type=leave_type, period_start__lte=as_of, period_end__gte=as_of
    ).first()


def approve_leave_request(*, leave_request, actor=None):
    """核准請假：先確認對應期間的 LeaveBalance 餘額足夠才放行，再扣除天數。
    找不到對應餘額紀錄時維持原行為（放行，不阻擋——餘額主檔設定屬於另一個
    管理面向，不應該讓沒設定餘額的員工完全無法請假），但只要找得到餘額紀錄，
    餘額不足就必須擋下。"""
    balance = find_current_balance(employee=leave_request.employee, leave_type=leave_request.leave_type, as_of=leave_request.start_date)
    if balance is not None and balance.remaining_days < leave_request.days:
        raise InsufficientLeaveBalance(remaining_days=balance.remaining_days, requested_days=leave_request.days)

    leave_request.status = LeaveRequestStatus.APPROVED
    leave_request.save(update_fields=["status"])

    if balance is not None:
        balance.used_days = F("used_days") + leave_request.days
        balance.save(update_fields=["used_days"])

    return leave_request


def reject_leave_request(*, leave_request, actor=None):
    leave_request.status = LeaveRequestStatus.REJECTED
    leave_request.save(update_fields=["status"])
    return leave_request


def sync_annual_leave_balances(employee, as_of=None):
    """依 apps.compliance.leave_accrual 的公式，為員工建立缺漏的特休週期餘額紀錄。
    冪等：只補建缺漏的週期，不覆蓋既有（可能已被人工調整/已使用）的紀錄。"""
    try:
        leave_type = LeaveType.objects.get(code=ANNUAL_LEAVE_TYPE_CODE)
    except LeaveType.DoesNotExist as exc:
        raise AnnualLeaveTypeNotConfigured(
            f"找不到代碼為 {ANNUAL_LEAVE_TYPE_CODE} 的假別，請先於假別主檔建立特休假別。"
        ) from exc

    created = []
    for period_start, period_end, days in annual_leave_periods(employee.hire_date, as_of=as_of):
        balance, was_created = LeaveBalance.objects.get_or_create(
            employee=employee,
            leave_type=leave_type,
            period_start=period_start,
            defaults={"period_end": period_end, "granted_days": Decimal(days)},
        )
        if was_created:
            created.append(balance)
    return created


def sync_annual_leave_balances_for_all_active_employees():
    """供 management command（手動操作）與 Celery beat 排程（apps.leave.tasks）
    共用的迴圈邏輯，避免兩處各自重複一份「找出所有在職員工、逐一同步特休餘額」。"""
    from apps.employees.models import Employee, EmploymentStatus

    total_created = 0
    for employee in Employee.objects.filter(employment_status=EmploymentStatus.ACTIVE):
        created = sync_annual_leave_balances(employee)
        total_created += len(created)
    return total_created


def adjust_leave_balance(*, balance, granted_days=None, used_days=None, actor=None, reason="", request=None):
    """管理者手動調整假別餘額（非核准觸發的異動路徑）。目前 Django Admin 的
    LeaveBalanceAdmin 直接編輯欄位、透過 AuditedAdminMixin 自動稽核，
    與 RoleAssignment/LocationGroupPermission 等其他 Admin 一致，暫不強改；
    這個函式保留給日後若開放非 Admin（例如 API）調整入口時使用。"""
    from apps.audit.models import ActionType
    from apps.common.audit import record_audit_event

    before = {"granted_days": str(balance.granted_days), "used_days": str(balance.used_days)}
    update_fields = []
    if granted_days is not None:
        balance.granted_days = granted_days
        update_fields.append("granted_days")
    if used_days is not None:
        balance.used_days = used_days
        update_fields.append("used_days")
    if update_fields:
        balance.save(update_fields=update_fields)

    record_audit_event(
        actor=actor,
        action=ActionType.LEAVE_BALANCE_ADJUSTMENT,
        target=balance,
        before=before,
        after={"granted_days": str(balance.granted_days), "used_days": str(balance.used_days)},
        reason=reason,
        request=request,
    )
    return balance
