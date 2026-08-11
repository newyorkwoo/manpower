import datetime

import pytest
from rest_framework.test import APIClient

from apps.accounts.models import Role, ScopeType
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.employees.tests.factories import EmployeeFactory
from apps.organizations.tests.factories import DepartmentFactory


def authenticated_client(user):
    client = APIClient()
    client.force_authenticate(user=user)
    return client


@pytest.mark.django_db
def test_employee_list_requires_authentication():
    client = APIClient()

    response = client.get("/api/employees/")

    assert response.status_code == 401


@pytest.mark.django_db
def test_employee_list_is_scoped_to_dept_manager_department():
    user = UserFactory()
    own_dept = DepartmentFactory()
    other_dept = DepartmentFactory()
    RoleAssignmentFactory(
        user=user,
        role=Role.DEPT_MANAGER,
        scope_type=ScopeType.DEPARTMENT,
        department=own_dept,
        effective_from=datetime.date(2024, 1, 1),
    )
    in_scope = EmployeeFactory(department=own_dept)
    EmployeeFactory(department=other_dept)

    response = authenticated_client(user).get("/api/employees/")

    assert response.status_code == 200
    returned_ids = {row["id"] for row in response.data["results"]}
    assert returned_ids == {str(in_scope.id)}


@pytest.mark.django_db
def test_employee_detail_response_excludes_national_id():
    user = UserFactory()
    RoleAssignmentFactory(
        user=user, role=Role.SUPER_ADMIN, scope_type=ScopeType.COMPANY_WIDE, effective_from=datetime.date(2024, 1, 1)
    )
    employee = EmployeeFactory(national_id="A123456789")

    response = authenticated_client(user).get(f"/api/employees/{employee.id}/")

    assert response.status_code == 200
    assert "national_id" not in response.data
