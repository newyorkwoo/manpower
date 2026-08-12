import datetime
from decimal import Decimal

import pytest

from apps.employees.tests.factories import EmployeeFactory
from apps.leave.models import LeaveBalance, LeaveRequestStatus, LeaveType
from apps.leave.services import (
    AnnualLeaveTypeNotConfigured,
    InsufficientLeaveBalance,
    approve_leave_request,
    count_leave_days,
    sync_annual_leave_balances,
)
from apps.leave.tests.factories import LeaveBalanceFactory, LeaveRequestFactory


@pytest.mark.django_db
def test_count_leave_days_delegates_to_compliance_workdays():
    # 2024-06-03 是週一
    assert count_leave_days(datetime.date(2024, 6, 3), datetime.date(2024, 6, 3), legal_entity_id=None) == 1


@pytest.mark.django_db
def test_approve_leave_request_deducts_balance_when_sufficient():
    leave_request = LeaveRequestFactory()  # 預設 1 天
    balance = LeaveBalanceFactory(
        employee=leave_request.employee,
        leave_type=leave_request.leave_type,
        period_start=leave_request.start_date,
        period_end=leave_request.start_date,
        granted_days=Decimal("5"),
        used_days=Decimal("0"),
    )

    approve_leave_request(leave_request=leave_request)

    leave_request.refresh_from_db()
    balance.refresh_from_db()
    assert leave_request.status == LeaveRequestStatus.APPROVED
    assert balance.used_days == Decimal("1")


@pytest.mark.django_db
def test_approve_leave_request_rejects_when_balance_insufficient():
    """過去完全沒有這項檢查——即使找得到 LeaveBalance 紀錄，餘額不夠也照樣核准。"""
    leave_request = LeaveRequestFactory(
        start_date=datetime.date(2024, 6, 3), end_date=datetime.date(2024, 6, 4)  # 週一~週二，2 天
    )
    LeaveBalanceFactory(
        employee=leave_request.employee,
        leave_type=leave_request.leave_type,
        period_start=leave_request.start_date,
        period_end=leave_request.start_date,
        granted_days=Decimal("1"),
        used_days=Decimal("0"),
    )

    with pytest.raises(InsufficientLeaveBalance):
        approve_leave_request(leave_request=leave_request)

    leave_request.refresh_from_db()
    assert leave_request.status == LeaveRequestStatus.PENDING


@pytest.mark.django_db
def test_approve_leave_request_still_allows_approval_without_a_balance_record():
    """找不到對應假別餘額紀錄時維持原行為：放行，不阻擋。"""
    leave_request = LeaveRequestFactory()

    approve_leave_request(leave_request=leave_request)

    leave_request.refresh_from_db()
    assert leave_request.status == LeaveRequestStatus.APPROVED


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
    balance = LeaveBalance.objects.get(
        employee=employee, leave_type__code="ANNUAL", period_start=datetime.date(2021, 1, 1)
    )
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
