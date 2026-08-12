import datetime

import pytest
from rest_framework.test import APIClient

from apps.accounts.tests.factories import UserFactory
from apps.compliance.models import Holiday
from apps.employees.tests.factories import EmployeeFactory
from apps.leave.models import LeaveRequest, OvertimeRequest
from apps.leave.tests.factories import LeaveTypeFactory
from apps.organizations.tests.factories import DepartmentFactory


def authenticated_client(user):
    client = APIClient()
    client.force_authenticate(user=user)
    return client


def department_with_manager():
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    return DepartmentFactory(manager=manager_employee), manager_user


@pytest.mark.django_db
def test_leave_types_listable_by_any_authenticated_user():
    user = UserFactory()
    LeaveTypeFactory(code="E2E-PERSONAL", name="事假")
    LeaveTypeFactory(code="E2E-SICK", name="病假", is_active=False)

    response = authenticated_client(user).get("/api/leave-types/")

    assert response.status_code == 200
    codes = {row["code"] for row in response.data["results"]}
    assert "E2E-PERSONAL" in codes
    assert "E2E-SICK" not in codes


@pytest.mark.django_db
def test_submit_leave_request_requires_linked_employee():
    user = UserFactory()
    leave_type = LeaveTypeFactory()

    response = authenticated_client(user).post(
        "/api/leave-requests/",
        {"leave_type": str(leave_type.id), "start_date": "2024-06-01", "end_date": "2024-06-01", "days": 1},
        format="json",
    )

    assert response.status_code == 403


@pytest.mark.django_db
def test_submit_leave_request_starts_approval_flow_with_department_manager():
    department, manager_user = department_with_manager()
    user = UserFactory()
    employee = EmployeeFactory(user=user, department=department)
    leave_type = LeaveTypeFactory()

    response = authenticated_client(user).post(
        "/api/leave-requests/",
        {"leave_type": str(leave_type.id), "start_date": "2024-06-03", "end_date": "2024-06-03"},
        format="json",
    )

    assert response.status_code == 201, response.data
    leave_request = LeaveRequest.objects.get(pk=response.data["id"])
    assert leave_request.employee == employee
    assert leave_request.days == 1
    assert leave_request.approval_flow is not None
    step = leave_request.approval_flow.steps.get()
    assert step.approver == manager_user


@pytest.mark.django_db
def test_submit_leave_request_rolled_back_when_no_manager_resolvable():
    department = DepartmentFactory(manager=None)
    user = UserFactory()
    EmployeeFactory(user=user, department=department)
    leave_type = LeaveTypeFactory()

    response = authenticated_client(user).post(
        "/api/leave-requests/",
        {"leave_type": str(leave_type.id), "start_date": "2024-06-01", "end_date": "2024-06-01", "days": 1},
        format="json",
    )

    assert response.status_code == 400
    assert LeaveRequest.objects.count() == 0


@pytest.mark.django_db
def test_leave_request_days_auto_calculated_excludes_weekend_and_holiday():
    department, _ = department_with_manager()
    user = UserFactory()
    employee = EmployeeFactory(user=user, department=department)
    leave_type = LeaveTypeFactory()
    # 2024-06-03（一）~ 2024-06-10（一）：扣除 06/08、06/09 週末，
    # 並將 06/04（二）設為國定假日，預期剩餘工作日為 5 天
    Holiday.objects.create(legal_entity=employee.legal_entity, date=datetime.date(2024, 6, 4), name="測試國定假日")

    response = authenticated_client(user).post(
        "/api/leave-requests/",
        {"leave_type": str(leave_type.id), "start_date": "2024-06-03", "end_date": "2024-06-10"},
        format="json",
    )

    assert response.status_code == 201, response.data
    assert response.data["days"] == "5.00"


@pytest.mark.django_db
def test_leave_request_rejects_range_with_no_working_days():
    department, _ = department_with_manager()
    user = UserFactory()
    EmployeeFactory(user=user, department=department)
    leave_type = LeaveTypeFactory()

    response = authenticated_client(user).post(
        "/api/leave-requests/",
        # 2024-06-08、06-09 為週六日
        {"leave_type": str(leave_type.id), "start_date": "2024-06-08", "end_date": "2024-06-09"},
        format="json",
    )

    assert response.status_code == 400
    assert LeaveRequest.objects.count() == 0


@pytest.mark.django_db
def test_calculate_days_preview_endpoint():
    department, _ = department_with_manager()
    user = UserFactory()
    EmployeeFactory(user=user, department=department)

    response = authenticated_client(user).get(
        "/api/leave-requests/calculate-days/",
        {"start_date": "2024-06-03", "end_date": "2024-06-07"},
    )

    assert response.status_code == 200
    assert response.data["days"] == 5


@pytest.mark.django_db
def test_submit_overtime_request_starts_approval_flow():
    department, manager_user = department_with_manager()
    user = UserFactory()
    EmployeeFactory(user=user, department=department)

    response = authenticated_client(user).post(
        "/api/overtime-requests/",
        {
            "date": "2024-06-01",
            "start_time": "18:00:00",
            "end_time": "20:00:00",
            "hours": 2,
            "day_type": "WORKDAY",
        },
        format="json",
    )

    assert response.status_code == 201, response.data
    overtime_request = OvertimeRequest.objects.get(pk=response.data["id"])
    assert overtime_request.approval_flow is not None
    assert overtime_request.approval_flow.steps.get().approver == manager_user


@pytest.mark.django_db
def test_submit_overtime_request_computes_statutory_pay_multiplier():
    department, _ = department_with_manager()
    user = UserFactory()
    EmployeeFactory(user=user, department=department)

    response = authenticated_client(user).post(
        "/api/overtime-requests/",
        {
            "date": "2024-06-01",
            "start_time": "09:00:00",
            "end_time": "12:00:00",
            "hours": 3,
            "day_type": "REST_DAY",
        },
        format="json",
    )

    assert response.status_code == 201, response.data
    assert response.data["pay_multiplier_breakdown"] == [
        {"hours": "2", "multiplier": "1.333"},
        {"hours": "1.00", "multiplier": "1.667"},
    ]
    assert response.data["total_pay_multiplier"] == "4.333"
