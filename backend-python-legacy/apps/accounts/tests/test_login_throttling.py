import pytest
from rest_framework.test import APIClient

from apps.accounts.tests.factories import UserFactory


@pytest.fixture
def user_with_password():
    user = UserFactory()
    user.set_password("correct-password")
    user.save()
    return user


@pytest.mark.django_db
def test_repeated_failed_logins_lock_out_further_attempts(user_with_password, settings):
    """見落差分析 D-3：同一帳號+IP 連續失敗達門檻後，即使密碼正確也應被鎖定。"""
    client = APIClient()
    limit = settings.AXES_FAILURE_LIMIT

    for _ in range(limit):
        response = client.post(
            "/api/auth/token/",
            {"employee_no": user_with_password.employee_no, "password": "wrong-password"},
        )
        assert response.status_code == 401

    locked_out_response = client.post(
        "/api/auth/token/",
        {"employee_no": user_with_password.employee_no, "password": "correct-password"},
    )

    assert locked_out_response.status_code in (401, 403)

    correct_login_response = client.post(
        "/api/auth/token/",
        {"employee_no": user_with_password.employee_no, "password": "correct-password"},
    )
    assert correct_login_response.status_code != 200
