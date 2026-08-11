import pytest

from apps.accounts.tests.factories import UserFactory
from apps.approvals.models import ApprovalStatus, ApprovalStepStatus
from apps.approvals.resolvers import ApprovalResolutionError, resolve_department_manager_approver
from apps.approvals.services import start_approval_flow
from apps.approvals.tests.factories import ApproverDelegationFactory
from apps.employees.tests.factories import EmployeeFactory
from apps.leave.tests.factories import LeaveRequestFactory
from apps.organizations.tests.factories import DepartmentFactory


@pytest.mark.django_db
def test_resolve_department_manager_approver_returns_managers_user():
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    department = DepartmentFactory(manager=manager_employee)
    employee = EmployeeFactory(department=department)

    assert resolve_department_manager_approver(employee) == manager_user


@pytest.mark.django_db
def test_resolve_department_manager_approver_raises_when_department_has_no_manager():
    department = DepartmentFactory(manager=None)
    employee = EmployeeFactory(department=department)

    with pytest.raises(ApprovalResolutionError):
        resolve_department_manager_approver(employee)


@pytest.mark.django_db
def test_resolve_department_manager_approver_raises_when_manager_has_no_user_account():
    manager_employee = EmployeeFactory(user=None)
    department = DepartmentFactory(manager=manager_employee)
    employee = EmployeeFactory(department=department)

    with pytest.raises(ApprovalResolutionError):
        resolve_department_manager_approver(employee)


@pytest.mark.django_db
def test_start_approval_flow_assigns_manager_when_no_delegation():
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    department = DepartmentFactory(manager=manager_employee)
    employee = EmployeeFactory(department=department)
    leave_request = LeaveRequestFactory(employee=employee)
    requester_user = UserFactory()

    flow = start_approval_flow(requester_user, leave_request)

    assert flow.status == ApprovalStatus.PENDING
    step = flow.steps.get()
    assert step.approver == manager_user
    assert step.delegated_from is None
    assert step.status == ApprovalStepStatus.PENDING
    assert flow.target == leave_request


@pytest.mark.django_db
def test_start_approval_flow_assigns_delegate_when_active_delegation_exists():
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    department = DepartmentFactory(manager=manager_employee)
    employee = EmployeeFactory(department=department)
    leave_request = LeaveRequestFactory(employee=employee)
    delegation = ApproverDelegationFactory(delegator=manager_user)

    flow = start_approval_flow(UserFactory(), leave_request)

    step = flow.steps.get()
    assert step.approver == delegation.delegate
    assert step.delegated_from == manager_user
