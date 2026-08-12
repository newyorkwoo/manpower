import datetime

import pytest
from rest_framework.test import APIClient

from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.approvals.models import ApprovalStatus, ApprovalStepStatus
from apps.approvals.services import start_approval_flow
from apps.approvals.tests.factories import ApproverDelegationFactory
from apps.employees.tests.factories import EmployeeFactory
from apps.leave.models import LeaveRequestStatus
from apps.leave.tests.factories import LeaveBalanceFactory, LeaveRequestFactory
from apps.organizations.tests.factories import DepartmentFactory


def authenticated_client(user):
    client = APIClient()
    client.force_authenticate(user=user)
    return client


def make_pending_leave_request(days=1):
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    department = DepartmentFactory(manager=manager_employee)
    employee = EmployeeFactory(user=UserFactory(), department=department)
    # 2024-06-03 為週一起算的連續工作日，確保 LeaveRequest.save() 自動試算出等於 days 的天數
    start_date = datetime.date(2024, 6, 3)
    end_date = start_date + datetime.timedelta(days=days - 1)
    leave_request = LeaveRequestFactory(employee=employee, start_date=start_date, end_date=end_date)
    flow = start_approval_flow(UserFactory(), leave_request)
    leave_request.approval_flow = flow
    leave_request.save(update_fields=["approval_flow"])
    step = flow.steps.get()
    return manager_user, employee, leave_request, step


@pytest.mark.django_db
def test_unrelated_user_gets_not_found_not_leaked_existence():
    """完全無關的使用者連這個簽核步驟存不存在都不該知道，回 404 而非 403（避免資訊洩漏）。"""
    _, _, _, step = make_pending_leave_request()
    other_user = UserFactory()

    response = authenticated_client(other_user).post(f"/api/approval-steps/{step.id}/approve/")

    assert response.status_code == 404
    step.refresh_from_db()
    assert step.status == ApprovalStepStatus.PENDING


@pytest.mark.django_db
def test_approval_step_list_includes_target_type_and_summary():
    manager_user, employee, leave_request, step = make_pending_leave_request(days=2)

    response = authenticated_client(manager_user).get("/api/approval-steps/")

    assert response.status_code == 200
    row = response.data["results"][0]
    assert row["target_type"] == "leaverequest"
    assert employee.name in row["target_summary"]
    assert str(leave_request.days) in row["target_summary"] or "2" in row["target_summary"]


@pytest.mark.django_db
def test_punch_correction_approval_summary_shows_taiwan_local_time():
    """corrected_timestamp 內部以 UTC 儲存，approval_summary 顯示給主管看時必須換算成台灣時間，
    否則主管看到的補打卡時間會與員工實際申請的時間相差 8 小時。"""
    import datetime

    from apps.attendance.models import CorrectionAction
    from apps.attendance.tests.factories import PunchCorrectionRequestFactory

    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    department = DepartmentFactory(manager=manager_employee)
    employee = EmployeeFactory(department=department)
    correction = PunchCorrectionRequestFactory(
        employee=employee,
        action=CorrectionAction.ADD,
        target_punch_record=None,
        corrected_timestamp=datetime.datetime(2026, 8, 8, 1, 0, tzinfo=datetime.timezone.utc),
    )
    flow = start_approval_flow(UserFactory(), correction)
    correction.approval_flow = flow
    correction.save(update_fields=["approval_flow"])
    step = flow.steps.get()

    response = authenticated_client(manager_user).get("/api/approval-steps/")

    assert response.status_code == 200
    row = response.data["results"][0]
    assert "09:00" in row["target_summary"]
    assert "01:00" not in row["target_summary"]


@pytest.mark.django_db
def test_approver_can_approve_and_leave_request_is_approved_and_balance_deducted():
    manager_user, employee, leave_request, step = make_pending_leave_request(days=2)
    balance = LeaveBalanceFactory(
        employee=employee,
        leave_type=leave_request.leave_type,
        period_start=leave_request.start_date.replace(month=1, day=1),
        period_end=leave_request.start_date.replace(month=12, day=31),
        granted_days=14,
        used_days=0,
    )

    response = authenticated_client(manager_user).post(
        f"/api/approval-steps/{step.id}/approve/", {"comment": "同意"}
    )

    assert response.status_code == 200
    step.refresh_from_db()
    assert step.status == ApprovalStepStatus.APPROVED
    assert step.comment == "同意"
    step.approval_flow.refresh_from_db()
    assert step.approval_flow.status == ApprovalStatus.APPROVED
    leave_request.refresh_from_db()
    assert leave_request.status == LeaveRequestStatus.APPROVED
    balance.refresh_from_db()
    assert balance.used_days == 2


@pytest.mark.django_db
def test_approve_api_rolls_back_when_balance_insufficient():
    """target.on_approved() 拋出的業務規則例外（餘額不足）要轉成 400，
    而且整個異動（step/flow/leave_request 狀態）都要回滾，不能留下
    「步驟顯示已核准，但實際申請仍卡在審核中」的不一致狀態。"""
    manager_user, employee, leave_request, step = make_pending_leave_request(days=2)
    LeaveBalanceFactory(
        employee=employee,
        leave_type=leave_request.leave_type,
        period_start=leave_request.start_date.replace(month=1, day=1),
        period_end=leave_request.start_date.replace(month=12, day=31),
        granted_days=1,
        used_days=0,
    )

    response = authenticated_client(manager_user).post(f"/api/approval-steps/{step.id}/approve/", {"comment": "同意"})

    assert response.status_code == 400
    step.refresh_from_db()
    assert step.status == ApprovalStepStatus.PENDING
    step.approval_flow.refresh_from_db()
    assert step.approval_flow.status == ApprovalStatus.PENDING
    leave_request.refresh_from_db()
    assert leave_request.status == LeaveRequestStatus.PENDING


@pytest.mark.django_db
def test_approver_can_reject():
    manager_user, employee, leave_request, step = make_pending_leave_request()

    response = authenticated_client(manager_user).post(
        f"/api/approval-steps/{step.id}/reject/", {"comment": "人力不足"}
    )

    assert response.status_code == 200
    leave_request.refresh_from_db()
    assert leave_request.status == LeaveRequestStatus.REJECTED

    RoleAssignmentFactory(user=leave_request.employee.user)
    requester_client = authenticated_client(leave_request.employee.user)
    detail_response = requester_client.get(f"/api/leave-requests/{leave_request.id}/")
    assert detail_response.status_code == 200
    assert detail_response.data["rejection_reason"] == "人力不足"


@pytest.mark.django_db
def test_already_processed_step_cannot_be_acted_again():
    manager_user, employee, leave_request, step = make_pending_leave_request()
    client = authenticated_client(manager_user)
    client.post(f"/api/approval-steps/{step.id}/approve/")

    response = client.post(f"/api/approval-steps/{step.id}/reject/")

    assert response.status_code == 400


@pytest.mark.django_db
def test_delegate_can_approve_on_behalf_of_manager():
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    department = DepartmentFactory(manager=manager_employee)
    employee = EmployeeFactory(department=department)
    leave_request = LeaveRequestFactory(employee=employee)
    delegation = ApproverDelegationFactory(delegator=manager_user)
    flow = start_approval_flow(UserFactory(), leave_request)
    step = flow.steps.get()

    response = authenticated_client(delegation.delegate).post(f"/api/approval-steps/{step.id}/approve/")

    assert response.status_code == 200
    # 原本的主管不能再對已由代理人處理的步驟採取行動
    manager_response = authenticated_client(manager_user).post(f"/api/approval-steps/{step.id}/reject/")
    assert manager_response.status_code == 403
