import datetime

import pytest
from rest_framework.test import APIClient

from apps.accounts.models import PRIVACY_NOTICE_VERSION, Role, ScopeType
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.employees.tests.factories import EmployeeFactory
from apps.organizations.tests.factories import DepartmentFactory


@pytest.fixture
def user_with_password():
    user = UserFactory()
    user.set_password("correct-password")
    user.save()
    return user


@pytest.mark.django_db
def test_login_with_correct_credentials_returns_tokens(user_with_password):
    client = APIClient()

    response = client.post(
        "/api/auth/token/",
        {"employee_no": user_with_password.employee_no, "password": "correct-password"},
    )

    assert response.status_code == 200
    assert "access" in response.data
    assert "refresh" in response.data


@pytest.mark.django_db
def test_login_with_wrong_password_is_rejected(user_with_password):
    client = APIClient()

    response = client.post(
        "/api/auth/token/",
        {"employee_no": user_with_password.employee_no, "password": "wrong-password"},
    )

    assert response.status_code == 401


@pytest.mark.django_db
def test_me_endpoint_requires_authentication():
    client = APIClient()

    response = client.get("/api/auth/me/")

    assert response.status_code == 401


@pytest.mark.django_db
def test_me_endpoint_returns_identity_and_active_roles(user_with_password):
    RoleAssignmentFactory(
        user=user_with_password,
        role=Role.DEPT_MANAGER,
        scope_type=ScopeType.DEPARTMENT,
        department=DepartmentFactory(),
        effective_from=datetime.date(2024, 1, 1),
    )
    client = APIClient()
    login = client.post(
        "/api/auth/token/",
        {"employee_no": user_with_password.employee_no, "password": "correct-password"},
    )
    client.credentials(HTTP_AUTHORIZATION=f"Bearer {login.data['access']}")

    response = client.get("/api/auth/me/")

    assert response.status_code == 200
    assert response.data["employee_no"] == user_with_password.employee_no
    assert len(response.data["active_roles"]) == 1
    assert response.data["active_roles"][0]["role"] == Role.DEPT_MANAGER


@pytest.mark.django_db
def test_me_endpoint_includes_linked_employee_profile(user_with_password):
    employee = EmployeeFactory(user=user_with_password, name="王小明")
    client = APIClient()
    login = client.post(
        "/api/auth/token/",
        {"employee_no": user_with_password.employee_no, "password": "correct-password"},
    )
    client.credentials(HTTP_AUTHORIZATION=f"Bearer {login.data['access']}")

    response = client.get("/api/auth/me/")

    assert response.status_code == 200
    assert response.data["employee"]["id"] == str(employee.id)
    assert response.data["employee"]["name"] == "王小明"


@pytest.mark.django_db
def test_me_endpoint_employee_is_null_when_unlinked(user_with_password):
    client = APIClient()
    login = client.post(
        "/api/auth/token/",
        {"employee_no": user_with_password.employee_no, "password": "correct-password"},
    )
    client.credentials(HTTP_AUTHORIZATION=f"Bearer {login.data['access']}")

    response = client.get("/api/auth/me/")

    assert response.status_code == 200
    assert response.data["employee"] is None


@pytest.mark.django_db
def test_me_endpoint_reports_unacknowledged_privacy_notice_by_default(user_with_password):
    client = APIClient()
    login = client.post(
        "/api/auth/token/",
        {"employee_no": user_with_password.employee_no, "password": "correct-password"},
    )
    client.credentials(HTTP_AUTHORIZATION=f"Bearer {login.data['access']}")

    response = client.get("/api/auth/me/")

    assert response.data["privacy_notice_ack_version"] == ""
    assert response.data["privacy_notice_ack_at"] is None
    assert response.data["privacy_notice_current_version"] == PRIVACY_NOTICE_VERSION


@pytest.mark.django_db
def test_privacy_notice_ack_requires_authentication():
    client = APIClient()

    response = client.post("/api/auth/privacy-notice/ack/")

    assert response.status_code == 401


@pytest.mark.django_db
def test_privacy_notice_ack_records_current_version_and_timestamp(user_with_password):
    client = APIClient()
    login = client.post(
        "/api/auth/token/",
        {"employee_no": user_with_password.employee_no, "password": "correct-password"},
    )
    client.credentials(HTTP_AUTHORIZATION=f"Bearer {login.data['access']}")

    response = client.post("/api/auth/privacy-notice/ack/")

    assert response.status_code == 200
    assert response.data["privacy_notice_ack_version"] == PRIVACY_NOTICE_VERSION
    assert response.data["privacy_notice_ack_at"] is not None
    user_with_password.refresh_from_db()
    assert user_with_password.privacy_notice_ack_version == PRIVACY_NOTICE_VERSION
