import datetime

import pytest

from apps.employees.models import EmploymentStatus
from apps.employees.tests.factories import EmployeeFactory
from apps.leave.models import LeaveBalance
from apps.leave.tasks import sync_annual_leave_balances_task


@pytest.mark.django_db
def test_sync_annual_leave_balances_task_creates_balances_for_active_employees():
    employee = EmployeeFactory(hire_date=datetime.date(2020, 1, 1), employment_status=EmploymentStatus.ACTIVE)
    EmployeeFactory(hire_date=datetime.date(2020, 1, 1), employment_status=EmploymentStatus.TERMINATED)

    total_created = sync_annual_leave_balances_task.apply().get()

    assert total_created > 0
    assert LeaveBalance.objects.filter(employee=employee, leave_type__code="ANNUAL").exists()


@pytest.mark.django_db
def test_sync_annual_leave_balances_task_is_idempotent():
    EmployeeFactory(hire_date=datetime.date(2020, 1, 1), employment_status=EmploymentStatus.ACTIVE)

    first_run = sync_annual_leave_balances_task.apply().get()
    second_run = sync_annual_leave_balances_task.apply().get()

    assert first_run > 0
    assert second_run == 0
