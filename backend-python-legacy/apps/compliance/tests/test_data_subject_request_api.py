import datetime

import pytest
from rest_framework.test import APIClient

from apps.accounts.models import Role, ScopeType
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.compliance.models import DataSubjectRequest, DataSubjectRequestStatus, DataSubjectRequestType
from apps.employees.tests.factories import EmployeeFactory
from apps.organizations.tests.factories import DepartmentFactory


def authenticated_client(user):
    client = APIClient()
    client.force_authenticate(user=user)
    return client


def self_scoped_employee():
    user = UserFactory()
    employee = EmployeeFactory(user=user)
    RoleAssignmentFactory(
        user=user, role=Role.EMPLOYEE, scope_type=ScopeType.SELF, effective_from=datetime.date(2024, 1, 1)
    )
    return user, employee


@pytest.mark.django_db
def test_creating_data_subject_request_requires_linked_employee():
    user = UserFactory()

    response = authenticated_client(user).post(
        "/api/data-subject-requests/",
        {"request_type": DataSubjectRequestType.ACCESS, "detail": "想確認系統存了哪些我的資料"},
        format="json",
    )

    assert response.status_code == 403


@pytest.mark.django_db
def test_employee_can_create_and_see_own_request():
    user, employee = self_scoped_employee()

    response = authenticated_client(user).post(
        "/api/data-subject-requests/",
        {"request_type": DataSubjectRequestType.DELETION, "detail": "離職後想申請刪除個資"},
        format="json",
    )

    assert response.status_code == 201, response.data
    request_obj = DataSubjectRequest.objects.get(pk=response.data["id"])
    assert request_obj.employee == employee
    assert request_obj.status == DataSubjectRequestStatus.PENDING
    assert request_obj.detail == "離職後想申請刪除個資"

    list_response = authenticated_client(user).get("/api/data-subject-requests/")
    assert list_response.status_code == 200
    assert len(list_response.data["results"]) == 1


@pytest.mark.django_db
def test_employee_cannot_see_others_requests():
    user, _ = self_scoped_employee()
    other_user, other_employee = self_scoped_employee()
    DataSubjectRequest.objects.create(
        employee=other_employee, request_type=DataSubjectRequestType.ACCESS, detail="別人的請求"
    )

    response = authenticated_client(user).get("/api/data-subject-requests/")

    assert response.status_code == 200
    assert response.data["results"] == []


@pytest.mark.django_db
def test_manager_sees_requests_within_department_scope():
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    department = DepartmentFactory(manager=manager_employee)
    RoleAssignmentFactory(
        user=manager_user,
        role=Role.DEPT_MANAGER,
        scope_type=ScopeType.DEPARTMENT,
        department=department,
        effective_from=datetime.date(2024, 1, 1),
    )
    report = EmployeeFactory(department=department)
    DataSubjectRequest.objects.create(
        employee=report, request_type=DataSubjectRequestType.CORRECTION, detail="部門編制有誤"
    )

    response = authenticated_client(manager_user).get("/api/data-subject-requests/")

    assert response.status_code == 200
    assert len(response.data["results"]) == 1


@pytest.mark.django_db
def test_data_subject_request_detail_is_encrypted_at_rest():
    from django.db import connection

    _, employee = self_scoped_employee()
    request_obj = DataSubjectRequest.objects.create(
        employee=employee, request_type=DataSubjectRequestType.ACCESS, detail="機密內容不該明文儲存"
    )

    with connection.cursor() as cursor:
        cursor.execute("SELECT detail FROM compliance_datasubjectrequest WHERE id = %s", [str(request_obj.pk)])
        raw_value = cursor.fetchone()[0]

    assert "機密內容" not in raw_value
