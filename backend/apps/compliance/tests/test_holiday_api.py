import datetime

import pytest
from rest_framework.test import APIClient

from apps.accounts.models import Role, ScopeType
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.compliance.models import Holiday
from apps.organizations.tests.factories import LegalEntityFactory


def authenticated_client(user):
    client = APIClient()
    client.force_authenticate(user=user)
    return client


@pytest.mark.django_db
def test_holiday_list_requires_authentication():
    client = APIClient()

    response = client.get("/api/holidays/")

    assert response.status_code == 401


@pytest.mark.django_db
def test_employee_role_cannot_access_holiday_api():
    user = UserFactory()
    RoleAssignmentFactory(
        user=user, role=Role.EMPLOYEE, scope_type=ScopeType.SELF, effective_from=datetime.date(2024, 1, 1)
    )

    response = authenticated_client(user).get("/api/holidays/")

    assert response.status_code == 403


@pytest.mark.django_db
def test_system_admin_only_sees_holidays_in_own_legal_entity():
    user = UserFactory()
    legal_entity = LegalEntityFactory()
    RoleAssignmentFactory(
        user=user,
        role=Role.SYSTEM_ADMIN,
        scope_type=ScopeType.LEGAL_ENTITY,
        legal_entity=legal_entity,
        effective_from=datetime.date(2024, 1, 1),
    )
    in_scope = Holiday.objects.create(legal_entity=legal_entity, date=datetime.date(2026, 1, 1), name="元旦")
    Holiday.objects.create(legal_entity=LegalEntityFactory(), date=datetime.date(2026, 1, 1), name="元旦")

    response = authenticated_client(user).get("/api/holidays/")

    assert response.status_code == 200
    returned_ids = {row["id"] for row in response.data["results"]}
    assert returned_ids == {str(in_scope.id)}


@pytest.mark.django_db
def test_super_admin_can_create_holiday():
    user = UserFactory()
    RoleAssignmentFactory(
        user=user, role=Role.SUPER_ADMIN, scope_type=ScopeType.COMPANY_WIDE, effective_from=datetime.date(2024, 1, 1)
    )
    legal_entity = LegalEntityFactory()

    response = authenticated_client(user).post(
        "/api/holidays/",
        {"legal_entity": str(legal_entity.id), "date": "2026-10-10", "name": "國慶日"},
        format="json",
    )

    assert response.status_code == 201, response.data
