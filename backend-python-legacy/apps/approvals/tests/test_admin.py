import pytest
from django.contrib import admin
from django.test import RequestFactory

from apps.accounts.tests.factories import UserFactory
from apps.approvals.admin import ApprovalFlowAdmin, ApprovalStepAdmin
from apps.approvals.models import ApprovalFlow, ApprovalStep
from apps.approvals.services import start_approval_flow
from apps.employees.tests.factories import EmployeeFactory
from apps.leave.tests.factories import LeaveRequestFactory
from apps.organizations.tests.factories import DepartmentFactory


def _staff_request():
    request = RequestFactory().get("/admin/")
    request.user = UserFactory(is_staff=True, is_superuser=True)
    return request


@pytest.mark.django_db
def test_approval_flow_admin_is_read_only():
    """過去 approvals 是唯一沒鎖唯讀的簽核相關 Admin，可以繞過 approve/reject API
    直接改狀態，跳過餘額檢查等業務規則與稽核路徑。"""
    manager_employee = EmployeeFactory(user=UserFactory())
    department = DepartmentFactory(manager=manager_employee)
    leave_request = LeaveRequestFactory(employee=EmployeeFactory(department=department))
    flow = start_approval_flow(UserFactory(), leave_request)

    admin_site = ApprovalFlowAdmin(ApprovalFlow, admin.site)
    request = _staff_request()

    assert admin_site.has_add_permission(request) is False
    assert admin_site.has_change_permission(request, obj=flow) is False
    assert admin_site.has_delete_permission(request, obj=flow) is False


@pytest.mark.django_db
def test_approval_step_admin_is_read_only():
    manager_employee = EmployeeFactory(user=UserFactory())
    department = DepartmentFactory(manager=manager_employee)
    leave_request = LeaveRequestFactory(employee=EmployeeFactory(department=department))
    flow = start_approval_flow(UserFactory(), leave_request)
    step = flow.steps.get()

    admin_site = ApprovalStepAdmin(ApprovalStep, admin.site)
    request = _staff_request()

    assert admin_site.has_add_permission(request) is False
    assert admin_site.has_change_permission(request, obj=step) is False
    assert admin_site.has_delete_permission(request, obj=step) is False
