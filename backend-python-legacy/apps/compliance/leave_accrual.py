"""純計算：勞基法第 38 條特休天數公式。

刻意不在這裡寫入 LeaveBalance（過去的 sync_annual_leave_balances 曾經放在這裡，
需要 lazy import apps.leave.models 才能寫入 leave app 擁有的表，是擁有權倒置——
compliance 該做的只有「算出數字」，寫入動作屬於 apps.leave.services，已搬過去）。
"""

from decimal import Decimal

from dateutil.relativedelta import relativedelta
from django.utils import timezone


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
