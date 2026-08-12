import pyotp
import pytest
from rest_framework.test import APIClient

from apps.accounts.tests.factories import UserFactory


@pytest.fixture
def user_with_password():
    user = UserFactory()
    user.set_password("correct-password")
    user.save()
    return user


def authenticated_client(user):
    client = APIClient()
    client.force_authenticate(user=user)
    return client


@pytest.mark.django_db
def test_mfa_setup_returns_secret_and_qr_code(user_with_password):
    response = authenticated_client(user_with_password).post("/api/auth/mfa/setup/")

    assert response.status_code == 200
    assert response.data["secret"]
    assert response.data["qr_code"].startswith("data:image/png;base64,")
    user_with_password.refresh_from_db()
    assert user_with_password.mfa_secret == response.data["secret"]
    assert user_with_password.mfa_enabled is False


@pytest.mark.django_db
def test_mfa_confirm_with_wrong_code_does_not_enable(user_with_password):
    authenticated_client(user_with_password).post("/api/auth/mfa/setup/")

    response = authenticated_client(user_with_password).post("/api/auth/mfa/confirm/", {"code": "000000"})

    assert response.status_code == 400
    user_with_password.refresh_from_db()
    assert user_with_password.mfa_enabled is False


@pytest.mark.django_db
def test_mfa_confirm_with_correct_code_enables_mfa(user_with_password):
    setup_response = authenticated_client(user_with_password).post("/api/auth/mfa/setup/")
    code = pyotp.TOTP(setup_response.data["secret"]).now()

    response = authenticated_client(user_with_password).post("/api/auth/mfa/confirm/", {"code": code})

    assert response.status_code == 200
    assert response.data["mfa_enabled"] is True
    user_with_password.refresh_from_db()
    assert user_with_password.mfa_enabled is True


@pytest.mark.django_db
def test_login_without_mfa_enabled_succeeds_with_just_password(user_with_password):
    client = APIClient()

    response = client.post(
        "/api/auth/token/",
        {"employee_no": user_with_password.employee_no, "password": "correct-password"},
    )

    assert response.status_code == 200
    assert "access" in response.data


@pytest.mark.django_db
def test_login_with_mfa_enabled_requires_code(user_with_password):
    setup_response = authenticated_client(user_with_password).post("/api/auth/mfa/setup/")
    code = pyotp.TOTP(setup_response.data["secret"]).now()
    authenticated_client(user_with_password).post("/api/auth/mfa/confirm/", {"code": code})
    client = APIClient()

    response = client.post(
        "/api/auth/token/",
        {"employee_no": user_with_password.employee_no, "password": "correct-password"},
    )

    assert response.status_code == 400
    assert response.data["mfa_required"] is True


@pytest.mark.django_db
def test_login_with_mfa_enabled_and_correct_code_succeeds(user_with_password):
    setup_response = authenticated_client(user_with_password).post("/api/auth/mfa/setup/")
    secret = setup_response.data["secret"]
    authenticated_client(user_with_password).post("/api/auth/mfa/confirm/", {"code": pyotp.TOTP(secret).now()})
    client = APIClient()

    response = client.post(
        "/api/auth/token/",
        {
            "employee_no": user_with_password.employee_no,
            "password": "correct-password",
            "mfa_code": pyotp.TOTP(secret).now(),
        },
    )

    assert response.status_code == 200
    assert "access" in response.data


@pytest.mark.django_db
def test_login_with_mfa_enabled_and_wrong_code_fails(user_with_password):
    setup_response = authenticated_client(user_with_password).post("/api/auth/mfa/setup/")
    secret = setup_response.data["secret"]
    authenticated_client(user_with_password).post("/api/auth/mfa/confirm/", {"code": pyotp.TOTP(secret).now()})
    client = APIClient()

    response = client.post(
        "/api/auth/token/",
        {
            "employee_no": user_with_password.employee_no,
            "password": "correct-password",
            "mfa_code": "000000",
        },
    )

    assert response.status_code == 400


@pytest.mark.django_db
def test_mfa_disable_requires_correct_password(user_with_password):
    setup_response = authenticated_client(user_with_password).post("/api/auth/mfa/setup/")
    secret = setup_response.data["secret"]
    authenticated_client(user_with_password).post("/api/auth/mfa/confirm/", {"code": pyotp.TOTP(secret).now()})

    wrong_password_response = authenticated_client(user_with_password).post(
        "/api/auth/mfa/disable/", {"password": "not-the-password"}
    )
    assert wrong_password_response.status_code == 400
    user_with_password.refresh_from_db()
    assert user_with_password.mfa_enabled is True

    response = authenticated_client(user_with_password).post(
        "/api/auth/mfa/disable/", {"password": "correct-password"}
    )
    assert response.status_code == 200
    user_with_password.refresh_from_db()
    assert user_with_password.mfa_enabled is False
    assert user_with_password.mfa_secret == ""
