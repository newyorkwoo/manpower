import pytest

from apps.accounts.tests.factories import UserFactory
from apps.approvals.models import ApprovalStatus, ApprovalStepStatus
from apps.approvals.resolvers import ApprovalResolutionError, resolve_department_manager_approver
from apps.approvals.services import advance_approval_flow, start_approval_flow
from apps.approvals.tests.factories import ApproverDelegationFactory
from apps.employees.tests.factories import EmployeeFactory
from apps.leave.models import LeaveRequestStatus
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


def test_start_approval_flow_rejects_target_not_conforming_to_approvable_protocol():
    class _BrokenApprovable:
        employee = None  # 缺少 on_approved/on_rejected/approval_summary/approval_levels_required

    with pytest.raises(AssertionError):
        start_approval_flow(None, _BrokenApprovable())


@pytest.mark.django_db
def test_multi_step_escalation_only_finalizes_after_every_level_approves(monkeypatch):
    """藉這次改寫真正做出多步簽核：兩層都要核准，target.on_approved() 才會被呼叫。"""
    from apps.leave.models import LeaveRequest

    monkeypatch.setattr(LeaveRequest, "approval_levels_required", property(lambda self: 2))

    top_manager_user = UserFactory()
    top_manager_employee = EmployeeFactory(user=top_manager_user)
    top_department = DepartmentFactory(manager=top_manager_employee)

    mid_manager_user = UserFactory()
    mid_manager_employee = EmployeeFactory(user=mid_manager_user)
    mid_department = DepartmentFactory(manager=mid_manager_employee, parent=top_department)

    employee = EmployeeFactory(department=mid_department)
    leave_request = LeaveRequestFactory(employee=employee)

    flow = start_approval_flow(UserFactory(), leave_request)

    assert flow.steps.count() == 1
    step1 = flow.steps.get(step_order=1)
    assert step1.approver == mid_manager_user

    step1 = advance_approval_flow(step=step1, approved=True, actor=mid_manager_user, comment="部門主管同意")

    flow.refresh_from_db()
    leave_request.refresh_from_db()
    assert step1.status == ApprovalStepStatus.APPROVED
    assert flow.status == ApprovalStatus.PENDING  # 還沒到最後一層，流程尚未落定
    assert leave_request.status == LeaveRequestStatus.PENDING  # on_approved 還沒被呼叫

    assert flow.steps.count() == 2
    step2 = flow.steps.get(step_order=2)
    assert step2.approver == top_manager_user
    assert step2.status == ApprovalStepStatus.PENDING

    advance_approval_flow(step=step2, approved=True, actor=top_manager_user, comment="上層主管最終核准")

    flow.refresh_from_db()
    leave_request.refresh_from_db()
    assert flow.status == ApprovalStatus.APPROVED
    assert leave_request.status == LeaveRequestStatus.APPROVED


@pytest.mark.django_db
def test_multi_step_escalation_rejection_at_first_level_ends_flow_immediately(monkeypatch):
    from apps.leave.models import LeaveRequest

    monkeypatch.setattr(LeaveRequest, "approval_levels_required", property(lambda self: 2))

    top_manager_user = UserFactory()
    top_manager_employee = EmployeeFactory(user=top_manager_user)
    top_department = DepartmentFactory(manager=top_manager_employee)

    mid_manager_user = UserFactory()
    mid_manager_employee = EmployeeFactory(user=mid_manager_user)
    mid_department = DepartmentFactory(manager=mid_manager_employee, parent=top_department)

    employee = EmployeeFactory(department=mid_department)
    leave_request = LeaveRequestFactory(employee=employee)

    flow = start_approval_flow(UserFactory(), leave_request)
    step1 = flow.steps.get(step_order=1)

    advance_approval_flow(step=step1, approved=False, actor=mid_manager_user, comment="人力不足")

    flow.refresh_from_db()
    leave_request.refresh_from_db()
    assert flow.status == ApprovalStatus.REJECTED
    assert leave_request.status == LeaveRequestStatus.REJECTED
    assert flow.steps.count() == 1  # 沒有建立第二層步驟
