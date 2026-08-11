from decimal import Decimal

from dateutil.relativedelta import relativedelta
from django.utils import timezone

ANNUAL_LEAVE_TYPE_CODE = "ANNUAL"


class AnnualLeaveTypeNotConfigured(Exception):
    """尚未於假別主檔建立代碼為 ANNUAL 的特休假別。"""


def annual_leave_days_for_whole_years(whole_years: int) -> Decimal:
    """勞基法第 38 條特休天數表（到職滿 1 年以上部分）。
    未滿 1 年的 3 日特休（到職滿 6 個月）由 annual_leave_periods 另行處理，不經過此函式。"""
    if whole_years < 1:
        raise ValueError("whole_years 必須 >= 1")
    if whole_years < 2:
        return Decimal("7")
    if whole_years < 3:
        return Decimal("10")
    if whole_years < 5:
        return Decimal("14")
    if whole_years < 10:
        return Decimal("15")
    # 10年以上：每滿1年加1日，加至30日為止
    extra_years = whole_years - 9
    return min(Decimal("15") + extra_years, Decimal("30"))


def annual_leave_periods(hire_date, as_of=None):
    """依到職週年制回傳目前為止已開始的特休區間清單：[(period_start, period_end, granted_days), ...]。
    到職滿 6 個月起才有特休（3日），滿 1 年後每個到職週年區間依年資天數表核發。"""
    as_of = as_of or timezone.now().date()
    periods = []

    six_month_mark = hire_date + relativedelta(months=6)
    one_year_mark = hire_date + relativedelta(years=1)
    if as_of >= six_month_mark:
        periods.append((six_month_mark, one_year_mark, Decimal("3")))

    whole_years = 1
    while True:
        period_start = hire_date + relativedelta(years=whole_years)
        if period_start > as_of:
            break
        period_end = hire_date + relativedelta(years=whole_years + 1)
        days = annual_leave_days_for_whole_years(whole_years)
        periods.append((period_start, period_end, days))
        whole_years += 1

    return periods


def sync_annual_leave_balances(employee, as_of=None):
    """依 annual_leave_periods 的計算結果補齊員工的特休餘額紀錄。
    只新增缺少的區間，不覆蓋既有紀錄（避免蓋掉已使用天數或人工調整過的餘額）。"""
    from apps.leave.models import LeaveBalance, LeaveType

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
            defaults={"period_end": period_end, "granted_days": days},
        )
        if was_created:
            created.append(balance)
    return created
