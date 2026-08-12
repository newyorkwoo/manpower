import pytest

from apps.accounts.tests.factories import UserFactory
from apps.audit.models import ActionType, AuditLog
from apps.common.audit import record_audit_event


@pytest.mark.django_db
def test_record_audit_event_creates_log_entry():
    actor = UserFactory()
    target = UserFactory()

    log = record_audit_event(
        actor=actor,
        action=ActionType.ROLE_ASSIGNMENT_CHANGE,
        target=target,
        before={"role": "EMPLOYEE"},
        after={"role": "DEPT_MANAGER"},
        reason="測試",
    )

    assert AuditLog.objects.count() == 1
    assert log.actor == actor
    assert log.object_id == target.pk
    assert log.old_value == {"role": "EMPLOYEE"}
    assert log.new_value == {"role": "DEPT_MANAGER"}
    assert log.reason == "測試"


@pytest.mark.django_db
def test_record_audit_event_extracts_request_metadata(rf):
    actor = UserFactory()
    target = UserFactory()
    request = rf.post("/", REMOTE_ADDR="1.2.3.4", HTTP_USER_AGENT="pytest-agent")

    log = record_audit_event(actor=actor, action=ActionType.DATA_EXPORT, target=target, request=request)

    assert log.ip_address == "1.2.3.4"
    assert log.user_agent == "pytest-agent"
