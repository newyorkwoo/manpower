import datetime
from decimal import Decimal

import pytest

from apps.compliance.leave_accrual import (
    AnnualLeaveTypeNotConfigured,
    annual_leave_days_for_whole_years,
    annual_leave_periods,
    sync_annual_leave_balances,
)
from apps.employees.tests.factories import EmployeeFactory
from apps.leave.models import LeaveBalance, LeaveType


@pytest.mark.parametrize(
    "whole_years,expected_days",
    [
        (1, Decimal("7")),
        (2, Decimal("10")),
        (3, Decimal("14")),
        (4, Decimal("14")),
        (5, Decimal("15")),
        (9, Decimal("15")),
        (10, Decimal("16")),
        (11, Decimal("17")),
        (24, Decimal("30")),
        (25, Decimal("30")),
        (30, Decimal("30")),
    ],
)
def test_annual_leave_days_for_whole_years_matches_statutory_table(whole_years, expected_days):
    assert annual_leave_days_for_whole_years(whole_years) == expected_days


def test_annual_leave_days_for_whole_years_rejects_zero():
    with pytest.raises(ValueError):
        annual_leave_days_for_whole_years(0)


def test_annual_leave_periods_before_six_months_is_empty():
    hire_date = datetime.date(2024, 1, 1)
    as_of = datetime.date(2024, 3, 1)  # 到職 2 個月

    assert annual_leave_periods(hire_date, as_of=as_of) == []


def test_annual_leave_periods_after_six_months_grants_three_days():
    hire_date = datetime.date(2024, 1, 1)
    as_of = datetime.date(2024, 8, 1)  # 到職滿 7 個月，未滿 1 年

    periods = annual_leave_periods(hire_date, as_of=as_of)

    assert periods == [(datetime.date(2024, 7, 1), datetime.date(2025, 1, 1), Decimal("3"))]


def test_annual_leave_periods_accumulates_across_anniversaries():
    hire_date = datetime.date(2020, 1, 1)
    as_of = datetime.date(2023, 6, 1)  # 已過 3 個週年 (2021, 2022, 2023)

    periods = annual_leave_periods(hire_date, as_of=as_of)

    # 6個月區間 + 2021(1年,7日) + 2022(2年,10日) + 2023(3年,14日)
    assert len(periods) == 4
    assert periods[-1] == (datetime.date(2023, 1, 1), datetime.date(2024, 1, 1), Decimal("14"))


@pytest.mark.django_db
def test_sync_annual_leave_balances_creates_expected_records():
    employee = EmployeeFactory(hire_date=datetime.date(2020, 1, 1))

    created = sync_annual_leave_balances(employee, as_of=datetime.date(2023, 6, 1))

    assert len(created) == 4
    assert LeaveBalance.objects.filter(employee=employee, leave_type__code="ANNUAL").count() == 4


@pytest.mark.django_db
def test_sync_annual_leave_balances_is_idempotent_and_preserves_used_days():
    employee = EmployeeFactory(hire_date=datetime.date(2020, 1, 1))
    sync_annual_leave_balances(employee, as_of=datetime.date(2021, 6, 1))
    balance = LeaveBalance.objects.get(employee=employee, leave_type__code="ANNUAL", period_start=datetime.date(2021, 1, 1))
    balance.used_days = Decimal("2")
    balance.save(update_fields=["used_days"])

    created_again = sync_annual_leave_balances(employee, as_of=datetime.date(2021, 6, 1))

    assert created_again == []
    balance.refresh_from_db()
    assert balance.used_days == Decimal("2")


@pytest.mark.django_db
def test_sync_annual_leave_balances_raises_when_annual_leave_type_missing():
    LeaveType.objects.filter(code="ANNUAL").delete()
    employee = EmployeeFactory(hire_date=datetime.date(2020, 1, 1))

    with pytest.raises(AnnualLeaveTypeNotConfigured):
        sync_annual_leave_balances(employee, as_of=datetime.date(2021, 6, 1))
