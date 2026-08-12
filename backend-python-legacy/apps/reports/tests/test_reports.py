import datetime

import pytest
from django.utils import timezone
from rest_framework.test import APIClient

from apps.accounts.models import Role, ScopeType
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.attendance.models import AnomalyReason, PunchType
from apps.attendance.tests.factories import PunchRecordFactory
from apps.audit.models import ActionType, AuditLog
from apps.employees.tests.factories import EmployeeFactory
from apps.leave.models import LeaveRequestStatus, OvertimeRequestStatus
from apps.leave.tests.factories import LeaveBalanceFactory, LeaveRequestFactory, OvertimeRequestFactory
from apps.locations.tests.factories import LocationFactory
from apps.organizations.tests.factories import DepartmentFactory


def authenticated_client(user):
    client = APIClient()
    client.force_authenticate(user=user)
    return client


def manager_with_employee():
    manager_user = UserFactory()
    department = DepartmentFactory()
    RoleAssignmentFactory(
        user=manager_user,
        role=Role.DEPT_MANAGER,
        scope_type=ScopeType.DEPARTMENT,
        department=department,
        effective_from=datetime.date(2024, 1, 1),
    )
    employee = EmployeeFactory(department=department)
    return manager_user, employee


@pytest.mark.django_db
@pytest.mark.parametrize(
    "url",
    [
        "/api/reports/monthly-attendance/?year=2026&month=8",
        "/api/reports/overtime-payroll/?year=2026&month=8",
        "/api/reports/leave-balances/",
    ],
)
def test_plain_employee_cannot_access_reports(url):
    user = UserFactory()
    RoleAssignmentFactory(
        user=user, role=Role.EMPLOYEE, scope_type=ScopeType.SELF, effective_from=datetime.date(2024, 1, 1)
    )

    response = authenticated_client(user).get(url)

    assert response.status_code == 403


@pytest.mark.django_db
def test_monthly_attendance_report_requires_year_and_month():
    manager_user, _ = manager_with_employee()

    response = authenticated_client(manager_user).get("/api/reports/monthly-attendance/")

    assert response.status_code == 400


@pytest.mark.django_db
def test_monthly_attendance_report_aggregates_scoped_employees():
    manager_user, employee = manager_with_employee()
    other_employee = EmployeeFactory()  # 不同部門，manager 看不到
    location = LocationFactory()

    aware = timezone.make_aware(datetime.datetime(2026, 8, 3, 9, 0))
    PunchRecordFactory(
        employee=employee, location=location, punch_type=PunchType.CLOCK_IN, effective_timestamp=aware
    )
    PunchRecordFactory(
        employee=employee,
        location=location,
        punch_type=PunchType.CLOCK_IN,
        effective_timestamp=timezone.make_aware(datetime.datetime(2026, 8, 4, 9, 0)),
        is_anomaly=True,
        anomaly_reasons=[AnomalyReason.OUT_OF_FENCE],
    )
    OvertimeRequestFactory(
        employee=employee,
        date=datetime.date(2026, 8, 3),
        hours=2,
        day_type="WORKDAY",
        status=OvertimeRequestStatus.APPROVED,
    )
    LeaveRequestFactory(
        employee=employee,
        start_date=datetime.date(2026, 8, 10),
        end_date=datetime.date(2026, 8, 10),
        days=1,
        status=LeaveRequestStatus.APPROVED,
    )
    PunchRecordFactory(employee=other_employee, location=location, effective_timestamp=aware)

    response = authenticated_client(manager_user).get("/api/reports/monthly-attendance/?year=2026&month=8")

    assert response.status_code == 200, response.data
    results = response.data["results"]
    assert len(results) == 1
    row = results[0]
    assert row["employee_no"] == employee.employee_no
    assert row["work_days"] == 2
    assert row["anomaly_count"] == 1
    assert row["overtime_hours"] == "2.00"
    assert row["leave_days"] == "1.00"


@pytest.mark.django_db
def test_monthly_attendance_report_csv_export():
    manager_user, employee = manager_with_employee()
    location = LocationFactory()
    PunchRecordFactory(
        employee=employee,
        location=location,
        punch_type=PunchType.CLOCK_IN,
        effective_timestamp=timezone.make_aware(datetime.datetime(2026, 8, 3, 9, 0)),
    )

    response = authenticated_client(manager_user).get(
        "/api/reports/monthly-attendance/?year=2026&month=8&export=csv"
    )

    assert response.status_code == 200
    assert response["Content-Type"] == "text/csv"
    assert "attachment" in response["Content-Disposition"]
    body = b"".join(response.streaming_content) if response.streaming else response.content
    assert "員工編號".encode("utf-8") in body

    log = AuditLog.objects.get(action_type=ActionType.DATA_EXPORT, object_id=manager_user.pk)
    assert log.actor == manager_user
    assert log.new_value["row_count"] == 1


@pytest.mark.django_db
def test_overtime_payroll_report_returns_approved_only():
    manager_user, employee = manager_with_employee()
    OvertimeRequestFactory(
        employee=employee,
        date=datetime.date(2026, 8, 5),
        hours=3,
        day_type="WORKDAY",
        status=OvertimeRequestStatus.APPROVED,
    )
    OvertimeRequestFactory(
        employee=employee,
        date=datetime.date(2026, 8, 6),
        hours=1,
        day_type="WORKDAY",
        status=OvertimeRequestStatus.PENDING,
    )

    response = authenticated_client(manager_user).get("/api/reports/overtime-payroll/?year=2026&month=8")

    assert response.status_code == 200
    results = response.data["results"]
    assert len(results) == 1
    assert results[0]["hours"] == "3.00"
    assert results[0]["total_pay_multiplier"]


@pytest.mark.django_db
def test_monthly_attendance_report_splits_cross_month_leave_by_overlap():
    """已知簡化的修正：過去用 start_date 所屬月份把整段請假天數全部歸屬給起始月，
    跨月請假（8/28 週五 ~ 9/1 週二）的 9 月份部分完全不會出現在 9 月報表裡。"""
    manager_user, employee = manager_with_employee()
    LeaveRequestFactory(
        employee=employee,
        start_date=datetime.date(2026, 8, 28),  # 週五
        end_date=datetime.date(2026, 9, 1),  # 隔週二
        status=LeaveRequestStatus.APPROVED,
    )
    # 8/28(五) 8/29(六) 8/30(日) 8/31(一) 9/1(二)
    # 8月工作日：8/28、8/31 = 2 天；9月工作日：9/1 = 1 天

    august_response = authenticated_client(manager_user).get("/api/reports/monthly-attendance/?year=2026&month=8")
    september_response = authenticated_client(manager_user).get("/api/reports/monthly-attendance/?year=2026&month=9")

    assert august_response.data["results"][0]["leave_days"] == "2.00"
    assert september_response.data["results"][0]["leave_days"] == "1.00"


@pytest.mark.django_db
def test_monthly_attendance_report_csv_export_is_rate_limited(monkeypatch):
    # SimpleRateThrottle.THROTTLE_RATES 在模組載入時就從 settings 讀入一份快照，
    # 之後改 settings.REST_FRAMEWORK 不會回頭影響它，所以直接改這個字典本身。
    from rest_framework.throttling import SimpleRateThrottle

    monkeypatch.setitem(SimpleRateThrottle.THROTTLE_RATES, "data-export", "1/hour")
    manager_user, employee = manager_with_employee()

    client = authenticated_client(manager_user)
    first = client.get("/api/reports/monthly-attendance/?year=2026&month=8&export=csv")
    second = client.get("/api/reports/monthly-attendance/?year=2026&month=8&export=csv")

    assert first.status_code == 200
    assert second.status_code == 429


@pytest.mark.django_db
def test_monthly_attendance_report_json_view_is_not_rate_limited(monkeypatch):
    """節流只套用在 ?export=csv，一般瀏覽報表（JSON）不受影響。"""
    from rest_framework.throttling import SimpleRateThrottle

    monkeypatch.setitem(SimpleRateThrottle.THROTTLE_RATES, "data-export", "1/hour")
    manager_user, employee = manager_with_employee()

    client = authenticated_client(manager_user)
    for _ in range(3):
        response = client.get("/api/reports/monthly-attendance/?year=2026&month=8")
        assert response.status_code == 200


@pytest.mark.django_db
def test_leave_balance_report_filters_by_as_of_period():
    manager_user, employee = manager_with_employee()
    LeaveBalanceFactory(
        employee=employee,
        period_start=datetime.date(2026, 1, 1),
        period_end=datetime.date(2026, 12, 31),
        granted_days=14,
        used_days=3,
    )
    LeaveBalanceFactory(
        employee=employee,
        period_start=datetime.date(2024, 1, 1),
        period_end=datetime.date(2024, 12, 31),
        granted_days=10,
        used_days=10,
    )

    response = authenticated_client(manager_user).get("/api/reports/leave-balances/?as_of=2026-06-01")

    assert response.status_code == 200
    results = response.data["results"]
    assert len(results) == 1
    assert results[0]["granted_days"] == "14.00"
    assert results[0]["remaining_days"] == "11.00"
