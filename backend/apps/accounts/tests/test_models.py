import datetime

import pytest
from django.db import IntegrityError, transaction

from apps.accounts.models import Role, RoleAssignment, ScopeType
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.organizations.tests.factories import DepartmentFactory, LegalEntityFactory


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


@pytest.mark.django_db
@pytest.mark.parametrize(
    "scope_type, extra",
    [
        (ScopeType.COMPANY_WIDE, {}),
        (ScopeType.SELF, {}),
        (ScopeType.LEGAL_ENTITY, {"legal_entity": True}),
        (ScopeType.DEPARTMENT, {"department": True}),
    ],
)
def test_role_assignment_accepts_scope_matching_target(scope_type, extra):
    kwargs = {}
    if extra.get("legal_entity"):
        kwargs["legal_entity"] = LegalEntityFactory()
    if extra.get("department"):
        kwargs["department"] = DepartmentFactory()

    RoleAssignmentFactory(scope_type=scope_type, **kwargs)


@pytest.mark.django_db
@pytest.mark.parametrize(
    "scope_type, kwargs_factory",
    [
        # DEPARTMENT 範圍卻沒有指定部門——過去完全沒有 DB 約束擋下這種不一致狀態。
        (ScopeType.DEPARTMENT, lambda: {}),
        # LEGAL_ENTITY 範圍卻沒有指定法人。
        (ScopeType.LEGAL_ENTITY, lambda: {}),
        # COMPANY_WIDE 範圍卻夾帶了部門——語意上應該是全公司範圍，不該有部門限定。
        (ScopeType.COMPANY_WIDE, lambda: {"department": DepartmentFactory()}),
        # SELF 範圍卻夾帶了法人。
        (ScopeType.SELF, lambda: {"legal_entity": LegalEntityFactory()}),
    ],
)
def test_role_assignment_rejects_scope_mismatched_with_target(scope_type, kwargs_factory):
    with pytest.raises(IntegrityError), transaction.atomic():
        RoleAssignmentFactory(scope_type=scope_type, **kwargs_factory())
