import datetime

import pytest
from rest_framework.test import APIClient

from apps.accounts.models import Role, ScopeType
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.audit.models import ActionType, AuditLog
from apps.employees.tests.factories import EmployeeFactory
from apps.locations.models import EmployeeLocationPermission, PermissionSource
from apps.locations.tests.factories import LocationFactory
from apps.organizations.tests.factories import LegalEntityFactory


def authenticated_client(user):
    client = APIClient()
    client.force_authenticate(user=user)
    return client


@pytest.mark.django_db
def test_non_admin_cannot_access_permission_api():
    user = UserFactory()
    RoleAssignmentFactory(
        user=user, role=Role.EMPLOYEE, scope_type=ScopeType.SELF, effective_from=datetime.date(2024, 1, 1)
    )

    response = authenticated_client(user).get("/api/employee-location-permissions/")

    assert response.status_code == 403


@pytest.mark.django_db
def test_super_admin_can_grant_permission_and_granted_by_is_recorded():
    admin = UserFactory()
    RoleAssignmentFactory(
        user=admin, role=Role.SUPER_ADMIN, scope_type=ScopeType.COMPANY_WIDE, effective_from=datetime.date(2024, 1, 1)
    )
    employee = EmployeeFactory()
    location = LocationFactory()

    response = authenticated_client(admin).post(
        "/api/employee-location-permissions/",
        {
            "employee": str(employee.id),
            "location": str(location.id),
            "permission_source": PermissionSource.INDIVIDUAL,
            "effective_from": "2024-01-01",
        },
        format="json",
    )

    assert response.status_code == 201, response.data
    created = EmployeeLocationPermission.objects.get(pk=response.data["id"])
    assert created.granted_by == admin


@pytest.mark.django_db
def test_granting_permission_via_api_writes_audit_log():
    """過去只有 Django Admin 端的等價操作會寫入 AuditLog，透過 API 建立/修改/刪除
    完全沒有稽核紀錄——這裡驗證 Phase 3 補上的稽核紀錄確實生效。"""
    admin = UserFactory()
    RoleAssignmentFactory(
        user=admin, role=Role.SUPER_ADMIN, scope_type=ScopeType.COMPANY_WIDE, effective_from=datetime.date(2024, 1, 1)
    )
    employee = EmployeeFactory()
    location = LocationFactory()

    response = authenticated_client(admin).post(
        "/api/employee-location-permissions/",
        {
            "employee": str(employee.id),
            "location": str(location.id),
            "permission_source": PermissionSource.INDIVIDUAL,
            "effective_from": "2024-01-01",
        },
        format="json",
    )
    assert response.status_code == 201, response.data

    log = AuditLog.objects.get(object_id=response.data["id"])
    assert log.actor == admin
    assert log.action_type == ActionType.LOCATION_PERMISSION_CHANGE

    delete_response = authenticated_client(admin).delete(f"/api/employee-location-permissions/{response.data['id']}/")
    assert delete_response.status_code == 204
    assert AuditLog.objects.filter(object_id=response.data["id"]).count() == 2


@pytest.mark.django_db
def test_system_admin_cannot_grant_permission_for_employee_outside_scope():
    admin = UserFactory()
    own_legal_entity = LegalEntityFactory()
    RoleAssignmentFactory(
        user=admin,
        role=Role.SYSTEM_ADMIN,
        scope_type=ScopeType.LEGAL_ENTITY,
        legal_entity=own_legal_entity,
        effective_from=datetime.date(2024, 1, 1),
    )
    outside_employee = EmployeeFactory(legal_entity=LegalEntityFactory())
    location = LocationFactory(legal_entity=own_legal_entity)

    response = authenticated_client(admin).post(
        "/api/employee-location-permissions/",
        {
            "employee": str(outside_employee.id),
            "location": str(location.id),
            "permission_source": PermissionSource.INDIVIDUAL,
            "effective_from": "2024-01-01",
        },
        format="json",
    )

    assert response.status_code == 400
    assert "employee" in response.data
