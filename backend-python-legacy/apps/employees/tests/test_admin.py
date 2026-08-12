import datetime

import pytest
from django.contrib import admin
from django.test import RequestFactory

from apps.accounts.models import Role, ScopeType
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.employees.admin import EmployeeAdmin
from apps.employees.models import Employee
from apps.employees.tests.factories import EmployeeFactory
from apps.organizations.tests.factories import DepartmentFactory


@pytest.mark.django_db
def test_employee_admin_scopes_queryset_to_department_manager_role():
    department = DepartmentFactory()
    in_scope = EmployeeFactory(department=department)
    out_of_scope = EmployeeFactory(department=DepartmentFactory())
    user = UserFactory(is_staff=True)
    RoleAssignmentFactory(
        user=user,
        role=Role.DEPT_MANAGER,
        scope_type=ScopeType.DEPARTMENT,
        department=department,
        effective_from=datetime.date(2024, 1, 1),
    )
    employee_admin = EmployeeAdmin(Employee, admin.site)
    request = RequestFactory().get("/admin/")
    request.user = user

    ids = set(employee_admin.get_queryset(request).values_list("pk", flat=True))

    assert ids == {in_scope.pk}
    assert out_of_scope.pk not in ids


@pytest.mark.django_db
def test_employee_admin_shows_nothing_without_active_role_even_for_django_superuser():
    """is_staff/is_superuser 是 Django 內建、獨立於 RoleAssignment 的另一套機制；
    Admin 查詢集合刻意不特例放行 is_superuser，避免繞過角色資料範圍限制（見 D-1）。"""
    EmployeeFactory()
    user = UserFactory(is_staff=True, is_superuser=True)
    employee_admin = EmployeeAdmin(Employee, admin.site)
    request = RequestFactory().get("/admin/")
    request.user = user

    assert employee_admin.get_queryset(request).count() == 0
