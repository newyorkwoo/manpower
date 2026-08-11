import pytest
from rest_framework.test import APIClient

from apps.accounts.tests.factories import UserFactory
from apps.attendance.tests.factories import PunchRecordFactory
from apps.audit.models import ActionType, AuditLog
from apps.employees.tests.factories import EmployeeFactory
from apps.leave.tests.factories import LeaveRequestFactory


def authenticated_client(user):
    client = APIClient()
    client.force_authenticate(user=user)
    return client


@pytest.mark.django_db
def test_my_data_export_requires_authentication():
    client = APIClient()

    response = client.get("/api/my-data/export/")

    assert response.status_code == 401


@pytest.mark.django_db
def test_my_data_export_requires_linked_employee():
    user = UserFactory()

    response = authenticated_client(user).get("/api/my-data/export/")

    assert response.status_code == 403


@pytest.mark.django_db
def test_my_data_export_returns_own_records_only():
    user = UserFactory()
    employee = EmployeeFactory(user=user)
    other_employee = EmployeeFactory()
    PunchRecordFactory(employee=employee)
    PunchRecordFactory(employee=other_employee)
    LeaveRequestFactory(employee=employee, reason="家中有事")
    LeaveRequestFactory(employee=other_employee, reason="不該看到這筆")

    response = authenticated_client(user).get("/api/my-data/export/")

    assert response.status_code == 200
    assert response.data["employee"]["id"] == str(employee.id)
    assert len(response.data["punch_records"]) == 1
    assert response.data["punch_records"][0]["employee"] == employee.id
    assert len(response.data["leave_requests"]) == 1
    assert response.data["leave_requests"][0]["reason"] == "家中有事"


@pytest.mark.django_db
def test_my_data_export_writes_audit_log():
    user = UserFactory()
    employee = EmployeeFactory(user=user)

    authenticated_client(user).get("/api/my-data/export/")

    log = AuditLog.objects.get(action_type=ActionType.DATA_EXPORT, object_id=employee.pk)
    assert log.actor == user
