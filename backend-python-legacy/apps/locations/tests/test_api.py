import datetime

import pytest
from rest_framework.test import APIClient

from apps.accounts.models import Role, ScopeType
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.employees.tests.factories import EmployeeFactory
from apps.locations.models import GrantType, PermissionSource
from apps.locations.tests.factories import TAIPEI_101, EmployeeLocationPermissionFactory, LocationFactory
from apps.organizations.tests.factories import LegalEntityFactory


def authenticated_client(user):
    client = APIClient()
    client.force_authenticate(user=user)
    return client


@pytest.mark.django_db
def test_location_list_requires_authentication():
    client = APIClient()

    response = client.get("/api/locations/")

    assert response.status_code == 401


@pytest.mark.django_db
def test_employee_role_cannot_access_location_api():
    user = UserFactory()
    RoleAssignmentFactory(
        user=user, role=Role.EMPLOYEE, scope_type=ScopeType.SELF, effective_from=datetime.date(2024, 1, 1)
    )

    response = authenticated_client(user).get("/api/locations/")

    assert response.status_code == 403


@pytest.mark.django_db
def test_system_admin_only_sees_locations_in_own_legal_entity():
    user = UserFactory()
    legal_entity = LegalEntityFactory()
    RoleAssignmentFactory(
        user=user,
        role=Role.SYSTEM_ADMIN,
        scope_type=ScopeType.LEGAL_ENTITY,
        legal_entity=legal_entity,
        effective_from=datetime.date(2024, 1, 1),
    )
    in_scope = LocationFactory(legal_entity=legal_entity)
    LocationFactory(legal_entity=LegalEntityFactory())

    response = authenticated_client(user).get("/api/locations/")

    assert response.status_code == 200
    returned_ids = {row["id"] for row in response.data["results"]}
    assert returned_ids == {str(in_scope.id)}


@pytest.mark.django_db
def test_system_admin_cannot_create_location_outside_own_legal_entity():
    user = UserFactory()
    own_legal_entity = LegalEntityFactory()
    other_legal_entity = LegalEntityFactory()
    RoleAssignmentFactory(
        user=user,
        role=Role.SYSTEM_ADMIN,
        scope_type=ScopeType.LEGAL_ENTITY,
        legal_entity=own_legal_entity,
        effective_from=datetime.date(2024, 1, 1),
    )

    response = authenticated_client(user).post(
        "/api/locations/",
        {
            "code": "NEWLOC",
            "name": "測試地點",
            "legal_entity": str(other_legal_entity.id),
            "point": {"type": "Point", "coordinates": [TAIPEI_101.x, TAIPEI_101.y]},
            "fence_type": "CIRCLE",
            "fence_radius_meters": 100,
            "effective_from": "2024-01-01",
        },
        format="json",
    )

    assert response.status_code == 400
    assert "legal_entity" in response.data


@pytest.mark.django_db
def test_super_admin_can_create_location_in_any_legal_entity():
    user = UserFactory()
    RoleAssignmentFactory(
        user=user, role=Role.SUPER_ADMIN, scope_type=ScopeType.COMPANY_WIDE, effective_from=datetime.date(2024, 1, 1)
    )
    legal_entity = LegalEntityFactory()

    response = authenticated_client(user).post(
        "/api/locations/",
        {
            "code": "NEWLOC2",
            "name": "測試地點2",
            "legal_entity": str(legal_entity.id),
            "point": {"type": "Point", "coordinates": [TAIPEI_101.x, TAIPEI_101.y]},
            "fence_type": "CIRCLE",
            "fence_radius_meters": 100,
            "effective_from": "2024-01-01",
        },
        format="json",
    )

    assert response.status_code == 201


@pytest.mark.django_db
def test_my_locations_requires_linked_employee():
    user = UserFactory()

    response = authenticated_client(user).get("/api/my-locations/")

    assert response.status_code == 403


@pytest.mark.django_db
def test_my_locations_returns_only_locations_with_active_grant():
    user = UserFactory()
    employee = EmployeeFactory(user=user)
    granted = LocationFactory(code="MYLOC-GRANT")
    not_granted = LocationFactory(code="MYLOC-NONE")
    EmployeeLocationPermissionFactory(
        employee=employee, location=granted, permission_source=PermissionSource.INDIVIDUAL, grant_type=GrantType.GRANT
    )

    response = authenticated_client(user).get("/api/my-locations/")

    assert response.status_code == 200
    returned_ids = {row["id"] for row in response.data["results"]}
    assert returned_ids == {str(granted.id)}
    assert str(not_granted.id) not in returned_ids


@pytest.mark.django_db
def test_my_locations_individual_revoke_overrides_department_grant():
    user = UserFactory()
    employee = EmployeeFactory(user=user)
    location = LocationFactory(code="MYLOC-REVOKED")
    EmployeeLocationPermissionFactory(
        employee=employee,
        location=location,
        permission_source=PermissionSource.DEPARTMENT,
        grant_type=GrantType.GRANT,
    )
    EmployeeLocationPermissionFactory(
        employee=employee,
        location=location,
        permission_source=PermissionSource.INDIVIDUAL,
        grant_type=GrantType.REVOKE,
    )

    response = authenticated_client(user).get("/api/my-locations/")

    assert response.status_code == 200
    assert response.data["results"] == []
