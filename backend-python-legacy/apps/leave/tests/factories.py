import datetime

import factory

from apps.employees.tests.factories import EmployeeFactory
from apps.leave.models import LeaveBalance, LeaveRequest, LeaveType, OvertimeRequest


class LeaveTypeFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = LeaveType

    code = factory.Sequence(lambda n: f"LT{n:03d}")
    name = "特休"


class LeaveBalanceFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = LeaveBalance

    employee = factory.SubFactory(EmployeeFactory)
    leave_type = factory.SubFactory(LeaveTypeFactory)
    period_start = datetime.date(2024, 1, 1)
    period_end = datetime.date(2024, 12, 31)
    granted_days = 14
    used_days = 0


class LeaveRequestFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = LeaveRequest

    employee = factory.SubFactory(EmployeeFactory)
    leave_type = factory.SubFactory(LeaveTypeFactory)
    # 2024-06-03 為週一，確保預設值不會落在例假／休息日而被自動試算為 0 天
    start_date = datetime.date(2024, 6, 3)
    end_date = datetime.date(2024, 6, 3)


class OvertimeRequestFactory(factory.django.DjangoModelFactory):
    class Meta:
        model = OvertimeRequest

    employee = factory.SubFactory(EmployeeFactory)
    date = datetime.date(2024, 6, 1)
    start_time = datetime.time(18, 0)
    end_time = datetime.time(20, 0)
    hours = 2
