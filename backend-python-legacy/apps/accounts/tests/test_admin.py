import datetime

import pytest
from django.contrib import admin
from django.test import RequestFactory

from apps.accounts.admin import UserAdmin
from apps.accounts.models import Role, ScopeType, User
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory


@pytest.mark.django_db
def test_cannot_delete_user_holding_active_super_admin_role():
    user = UserFactory()
    RoleAssignmentFactory(
        user=user, role=Role.SUPER_ADMIN, scope_type=ScopeType.COMPANY_WIDE, effective_from=datetime.date(2024, 1, 1)
    )
    user_admin = UserAdmin(User, admin.site)
    request = RequestFactory().get("/admin/")
    request.user = UserFactory(is_staff=True, is_superuser=True)

    assert user_admin.has_delete_permission(request, obj=user) is False


@pytest.mark.django_db
def test_can_delete_user_without_active_super_admin_role():
    user = UserFactory()
    user_admin = UserAdmin(User, admin.site)
    request = RequestFactory().get("/admin/")
    request.user = UserFactory(is_staff=True, is_superuser=True)

    assert user_admin.has_delete_permission(request, obj=user) is True
