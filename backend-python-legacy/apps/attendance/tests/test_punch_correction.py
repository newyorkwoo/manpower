import datetime

import pytest
from django.utils import timezone
from rest_framework.test import APIClient

from apps.accounts.models import Role, ScopeType
from apps.accounts.tests.factories import RoleAssignmentFactory, UserFactory
from apps.approvals.services import start_approval_flow
from apps.attendance.models import (
    CorrectionAction,
    PunchCorrectionRequest,
    PunchCorrectionRequestStatus,
    PunchRecord,
    PunchSource,
    PunchType,
)
from apps.attendance.tests.factories import PunchCorrectionRequestFactory, PunchRecordFactory
from apps.audit.models import ActionType, AuditLog
from apps.employees.tests.factories import EmployeeFactory
from apps.locations.tests.factories import TAIPEI_101, LocationFactory
from apps.organizations.tests.factories import DepartmentFactory


def authenticated_client(user):
    client = APIClient()
    client.force_authenticate(user=user)
    return client


def department_with_manager():
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    return DepartmentFactory(manager=manager_employee), manager_user


CORRECTED_TIME = "2024-06-01T09:00:00+08:00"


@pytest.mark.django_db
def test_submit_correction_requires_linked_employee():
    user = UserFactory()
    location = LocationFactory()

    response = authenticated_client(user).post(
        "/api/punch-corrections/",
        {
            "action": CorrectionAction.ADD,
            "location": str(location.id),
            "punch_type": PunchType.CLOCK_IN,
            "corrected_timestamp": CORRECTED_TIME,
            "reason": "忘記打卡",
        },
        format="json",
    )

    assert response.status_code == 403


@pytest.mark.django_db
def test_add_correction_starts_approval_flow():
    department, manager_user = department_with_manager()
    user = UserFactory()
    employee = EmployeeFactory(user=user, department=department)
    location = LocationFactory()

    response = authenticated_client(user).post(
        "/api/punch-corrections/",
        {
            "action": CorrectionAction.ADD,
            "location": str(location.id),
            "punch_type": PunchType.CLOCK_IN,
            "corrected_timestamp": CORRECTED_TIME,
            "reason": "忘記打卡",
        },
        format="json",
    )

    assert response.status_code == 201, response.data
    correction = PunchCorrectionRequest.objects.get(pk=response.data["id"])
    assert correction.employee == employee
    assert correction.approval_flow is not None
    assert correction.approval_flow.steps.get().approver == manager_user


@pytest.mark.django_db
def test_reason_is_required():
    department, _ = department_with_manager()
    user = UserFactory()
    EmployeeFactory(user=user, department=department)
    location = LocationFactory()

    response = authenticated_client(user).post(
        "/api/punch-corrections/",
        {
            "action": CorrectionAction.ADD,
            "location": str(location.id),
            "punch_type": PunchType.CLOCK_IN,
            "corrected_timestamp": CORRECTED_TIME,
            "reason": "",
        },
        format="json",
    )

    assert response.status_code == 400
    assert "reason" in response.data


@pytest.mark.django_db
def test_modify_action_requires_target_punch_record():
    department, _ = department_with_manager()
    user = UserFactory()
    EmployeeFactory(user=user, department=department)
    location = LocationFactory()

    response = authenticated_client(user).post(
        "/api/punch-corrections/",
        {
            "action": CorrectionAction.MODIFY,
            "location": str(location.id),
            "punch_type": PunchType.CLOCK_IN,
            "corrected_timestamp": CORRECTED_TIME,
            "reason": "打卡時間錯誤",
        },
        format="json",
    )

    assert response.status_code == 400
    assert "target_punch_record" in response.data


@pytest.mark.django_db
def test_add_action_rejects_target_punch_record():
    department, _ = department_with_manager()
    user = UserFactory()
    employee = EmployeeFactory(user=user, department=department)
    location = LocationFactory()
    existing = PunchRecordFactory(employee=employee, location=location)

    response = authenticated_client(user).post(
        "/api/punch-corrections/",
        {
            "action": CorrectionAction.ADD,
            "target_punch_record": str(existing.id),
            "location": str(location.id),
            "punch_type": PunchType.CLOCK_IN,
            "corrected_timestamp": CORRECTED_TIME,
            "reason": "忘記打卡",
        },
        format="json",
    )

    assert response.status_code == 400
    assert "target_punch_record" in response.data


@pytest.mark.django_db
def test_cannot_target_another_employees_punch_record():
    department, _ = department_with_manager()
    user = UserFactory()
    EmployeeFactory(user=user, department=department)
    location = LocationFactory()
    other_record = PunchRecordFactory(location=location)

    response = authenticated_client(user).post(
        "/api/punch-corrections/",
        {
            "action": CorrectionAction.MODIFY,
            "target_punch_record": str(other_record.id),
            "location": str(location.id),
            "punch_type": other_record.punch_type,
            "corrected_timestamp": CORRECTED_TIME,
            "reason": "打卡時間錯誤",
        },
        format="json",
    )

    assert response.status_code == 400
    assert "target_punch_record" in response.data


@pytest.mark.django_db
def test_approve_add_correction_creates_punch_record_and_audit_log():
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    department = DepartmentFactory(manager=manager_employee)
    employee = EmployeeFactory(department=department)
    location = LocationFactory()
    correction = PunchCorrectionRequestFactory(
        employee=employee, action=CorrectionAction.ADD, target_punch_record=None, location=location
    )
    flow = start_approval_flow(UserFactory(), correction)
    correction.approval_flow = flow
    correction.save(update_fields=["approval_flow"])
    step = flow.steps.get()

    response = authenticated_client(manager_user).post(
        f"/api/approval-steps/{step.id}/approve/", {"comment": "同意"}
    )

    assert response.status_code == 200
    correction.refresh_from_db()
    assert correction.status == PunchCorrectionRequestStatus.APPROVED

    record = PunchRecord.objects.get(employee=employee, source=PunchSource.MANUAL_CORRECTION)
    assert record.effective_timestamp == correction.corrected_timestamp
    assert record.punch_type == correction.punch_type

    audit_entry = AuditLog.objects.get(action_type=ActionType.MANUAL_PUNCH_CORRECTION, object_id=record.id)
    assert audit_entry.actor == manager_user
    assert audit_entry.old_value is None
    assert audit_entry.new_value["punch_record_id"] == str(record.id)
    assert audit_entry.reason == correction.reason


@pytest.mark.django_db
def test_approve_modify_correction_updates_punch_record_and_audit_log():
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    department = DepartmentFactory(manager=manager_employee)
    employee = EmployeeFactory(department=department)
    location = LocationFactory()
    original_record = PunchRecordFactory(employee=employee, location=location, punch_type=PunchType.CLOCK_IN)
    original_effective_at = original_record.effective_at
    new_time = timezone.now() - datetime.timedelta(days=1)

    correction = PunchCorrectionRequestFactory(
        employee=employee,
        action=CorrectionAction.MODIFY,
        target_punch_record=original_record,
        location=location,
        punch_type=original_record.punch_type,
        corrected_timestamp=new_time,
    )
    flow = start_approval_flow(UserFactory(), correction)
    correction.approval_flow = flow
    correction.save(update_fields=["approval_flow"])
    step = flow.steps.get()

    response = authenticated_client(manager_user).post(f"/api/approval-steps/{step.id}/approve/")

    assert response.status_code == 200
    correction.refresh_from_db()
    assert correction.status == PunchCorrectionRequestStatus.APPROVED

    original_record.refresh_from_db()
    assert original_record.source == PunchSource.MANUAL_CORRECTION
    assert original_record.effective_timestamp == new_time

    audit_entry = AuditLog.objects.get(action_type=ActionType.MANUAL_PUNCH_CORRECTION, object_id=original_record.id)
    assert audit_entry.old_value == {"effective_timestamp": original_effective_at.isoformat()}
    assert audit_entry.new_value == {"effective_timestamp": new_time.isoformat()}


@pytest.mark.django_db
def test_reject_correction_leaves_no_punch_record_or_audit_log():
    manager_user = UserFactory()
    manager_employee = EmployeeFactory(user=manager_user)
    department = DepartmentFactory(manager=manager_employee)
    employee = EmployeeFactory(department=department)
    location = LocationFactory()
    correction = PunchCorrectionRequestFactory(
        employee=employee, action=CorrectionAction.ADD, target_punch_record=None, location=location
    )
    flow = start_approval_flow(UserFactory(), correction)
    correction.approval_flow = flow
    correction.save(update_fields=["approval_flow"])
    step = flow.steps.get()

    response = authenticated_client(manager_user).post(
        f"/api/approval-steps/{step.id}/reject/", {"comment": "證據不足"}
    )

    assert response.status_code == 200
    correction.refresh_from_db()
    assert correction.status == PunchCorrectionRequestStatus.REJECTED
    assert not PunchRecord.objects.filter(employee=employee).exists()
    assert not AuditLog.objects.filter(action_type=ActionType.MANUAL_PUNCH_CORRECTION).exists()


@pytest.mark.django_db
def test_correction_request_list_is_scoped_to_visible_employees():
    manager_user = UserFactory()
    own_dept = DepartmentFactory()
    other_department = DepartmentFactory()
    RoleAssignmentFactory(
        user=manager_user,
        role=Role.DEPT_MANAGER,
        scope_type=ScopeType.DEPARTMENT,
        department=own_dept,
        effective_from=datetime.date(2024, 1, 1),
    )
    in_scope_employee = EmployeeFactory(department=own_dept)
    out_of_scope_employee = EmployeeFactory(department=other_department)
    PunchCorrectionRequestFactory(employee=in_scope_employee)
    PunchCorrectionRequestFactory(employee=out_of_scope_employee)

    response = authenticated_client(manager_user).get("/api/punch-corrections/")

    assert response.status_code == 200
    returned_employee_ids = {row["employee"] for row in response.data["results"]}
    assert returned_employee_ids == {in_scope_employee.id}
