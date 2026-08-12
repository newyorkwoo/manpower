import datetime

import pytest

from apps.accounts.models import Role, ScopeType
from apps.accounts.selectors import visible_employees_queryset
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.employees.tests.factories import EmployeeFactory
from apps.organizations.tests.factories import DepartmentFactory, LegalEntityFactory


@pytest.mark.django_db
def test_user_with_no_active_role_sees_nothing():
    user = UserFactory()
    EmployeeFactory()

    assert not visible_employees_queryset(user).exists()


@pytest.mark.django_db
def test_super_admin_sees_all_employees_across_legal_entities():
    user = UserFactory()
    RoleAssignmentFactory(
        user=user, role=Role.SUPER_ADMIN, scope_type=ScopeType.COMPANY_WIDE, effective_from=datetime.date(2024, 1, 1)
    )
    employee_a = EmployeeFactory(legal_entity=LegalEntityFactory())
    employee_b = EmployeeFactory(legal_entity=LegalEntityFactory())

    visible_ids = set(visible_employees_queryset(user).values_list("id", flat=True))

    assert visible_ids == {employee_a.id, employee_b.id}


@pytest.mark.django_db
def test_system_admin_sees_only_own_legal_entity():
    user = UserFactory()
    legal_entity = LegalEntityFactory()
    RoleAssignmentFactory(
        user=user,
        role=Role.SYSTEM_ADMIN,
        scope_type=ScopeType.LEGAL_ENTITY,
        legal_entity=legal_entity,
        effective_from=datetime.date(2024, 1, 1),
    )
    in_scope = EmployeeFactory(legal_entity=legal_entity)
    out_of_scope = EmployeeFactory(legal_entity=LegalEntityFactory())

    visible_ids = set(visible_employees_queryset(user).values_list("id", flat=True))

    assert visible_ids == {in_scope.id}
    assert out_of_scope.id not in visible_ids


@pytest.mark.django_db
def test_dept_manager_sees_own_and_subordinate_departments_only():
    user = UserFactory()
    legal_entity = LegalEntityFactory()
    own_dept = DepartmentFactory(legal_entity=legal_entity)
    sub_dept = DepartmentFactory(legal_entity=legal_entity, parent=own_dept)
    sibling_dept = DepartmentFactory(legal_entity=legal_entity)
    RoleAssignmentFactory(
        user=user,
        role=Role.DEPT_MANAGER,
        scope_type=ScopeType.DEPARTMENT,
        department=own_dept,
        effective_from=datetime.date(2024, 1, 1),
    )
    in_own = EmployeeFactory(legal_entity=legal_entity, department=own_dept)
    in_sub = EmployeeFactory(legal_entity=legal_entity, department=sub_dept)
    in_sibling = EmployeeFactory(legal_entity=legal_entity, department=sibling_dept)

    visible_ids = set(visible_employees_queryset(user).values_list("id", flat=True))

    assert visible_ids == {in_own.id, in_sub.id}
    assert in_sibling.id not in visible_ids


@pytest.mark.django_db
def test_employee_sees_only_self():
    user = UserFactory()
    own_employee = EmployeeFactory(user=user)
    EmployeeFactory()  # 另一位員工，不應可見
    RoleAssignmentFactory(
        user=user, role=Role.EMPLOYEE, scope_type=ScopeType.SELF, effective_from=datetime.date(2024, 1, 1)
    )

    visible_ids = set(visible_employees_queryset(user).values_list("id", flat=True))

    assert visible_ids == {own_employee.id}


@pytest.mark.django_db
def test_expired_role_grants_no_visibility():
    user = UserFactory()
    EmployeeFactory()
    RoleAssignmentFactory(
        user=user,
        role=Role.SUPER_ADMIN,
        scope_type=ScopeType.COMPANY_WIDE,
        effective_from=datetime.date(2020, 1, 1),
        effective_to=datetime.date(2021, 1, 1),
    )

    assert not visible_employees_queryset(user, as_of=datetime.date(2024, 1, 1)).exists()
