import datetime

import pytest

from apps.accounts.models import Role, RoleAssignment, ScopeType
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.organizations.tests.factories import DepartmentFactory


@pytest.mark.django_db
def test_expired_role_assignment_is_excluded_from_active_grants():
    user = UserFactory()
    department = DepartmentFactory()
    RoleAssignmentFactory(
        user=user,
        role=Role.DEPT_MANAGER,
        scope_type=ScopeType.DEPARTMENT,
        department=department,
        effective_from=datetime.date(2020, 1, 1),
        effective_to=datetime.date(2021, 1, 1),  # 已離職/調職，授權應視為失效
    )

    active_roles = RoleAssignment.objects.active(as_of=datetime.date(2024, 1, 1)).filter(user=user)

    assert not active_roles.exists()


@pytest.mark.django_db
def test_current_role_assignment_without_end_date_is_active():
    user = UserFactory()
    RoleAssignmentFactory(
        user=user,
        role=Role.SUPER_ADMIN,
        scope_type=ScopeType.COMPANY_WIDE,
        effective_from=datetime.date(2020, 1, 1),
        effective_to=None,
    )

    active_roles = RoleAssignment.objects.active(as_of=datetime.date(2024, 1, 1)).filter(user=user)

    assert active_roles.count() == 1
