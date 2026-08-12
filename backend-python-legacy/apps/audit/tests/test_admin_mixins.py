import datetime

import pytest
from django.contrib import admin
from django.test import RequestFactory

from apps.accounts.admin import RoleAssignmentAdmin
from apps.accounts.models import Role, RoleAssignment, ScopeType
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.audit.models import ActionType, AuditLog


@pytest.mark.django_db
def test_creating_role_assignment_via_admin_writes_audit_log():
    actor = UserFactory(is_staff=True, is_superuser=True)
    target_user = UserFactory()
    role_assignment = RoleAssignment(
        user=target_user,
        role=Role.DEPT_MANAGER,
        scope_type=ScopeType.SELF,
        effective_from=datetime.date(2024, 1, 1),
    )
    model_admin = RoleAssignmentAdmin(RoleAssignment, admin.site)
    request = RequestFactory().post("/admin/")
    request.user = actor

    model_admin.save_model(request, role_assignment, form=None, change=False)

    log = AuditLog.objects.get(object_id=role_assignment.pk)
    assert log.actor == actor
    assert log.action_type == "ROLE_ASSIGNMENT_CHANGE"
    assert log.old_value is None
    assert log.new_value["role"] == Role.DEPT_MANAGER


@pytest.mark.django_db
def test_deleting_role_assignment_via_admin_writes_audit_log_with_old_value():
    actor = UserFactory(is_staff=True, is_superuser=True)
    role_assignment = RoleAssignmentFactory(role=Role.DEPT_MANAGER)
    model_admin = RoleAssignmentAdmin(RoleAssignment, admin.site)
    request = RequestFactory().post("/admin/")
    request.user = actor
    deleted_pk = role_assignment.pk

    model_admin.delete_model(request, role_assignment)

    log = AuditLog.objects.get(object_id=deleted_pk, action_type=ActionType.ROLE_ASSIGNMENT_CHANGE)
    assert log.new_value is None
    assert log.old_value["role"] == Role.DEPT_MANAGER
    assert not RoleAssignment.objects.filter(pk=deleted_pk).exists()
