from io import StringIO

import pytest
from django.contrib.contenttypes.models import ContentType
from django.core.management import call_command
from django.utils import timezone

from apps.attendance.tests.factories import PunchRecordFactory
from apps.audit.models import ActionType, AuditLog
from apps.employees.tests.factories import EmployeeFactory


def _backdate(queryset, field, years):
    queryset.update(**{field: timezone.now() - timezone.timedelta(days=365 * years + 1)})


@pytest.mark.django_db
def test_dry_run_reports_counts_without_deleting():
    old_record = PunchRecordFactory()
    _backdate(old_record.__class__.objects.filter(pk=old_record.pk), "timestamp", 6)
    recent_record = PunchRecordFactory()
    out = StringIO()

    call_command("purge_expired_records", stdout=out)

    assert old_record.__class__.objects.filter(pk=old_record.pk).exists()
    assert old_record.__class__.objects.filter(pk=recent_record.pk).exists()
    assert "dry-run" in out.getvalue()


@pytest.mark.django_db
def test_confirm_deletes_only_records_past_retention_period():
    old_record = PunchRecordFactory()
    _backdate(old_record.__class__.objects.filter(pk=old_record.pk), "timestamp", 6)
    recent_record = PunchRecordFactory()

    call_command("purge_expired_records", "--confirm", stdout=StringIO())

    assert not old_record.__class__.objects.filter(pk=old_record.pk).exists()
    assert old_record.__class__.objects.filter(pk=recent_record.pk).exists()


@pytest.mark.django_db
def test_confirm_deletes_expired_audit_logs():
    employee = EmployeeFactory()
    old_log = AuditLog.objects.create(
        action_type=ActionType.MOCK_LOCATION_DETECTED,
        content_type=ContentType.objects.get_for_model(employee),
        object_id=employee.pk,
    )
    AuditLog.objects.filter(pk=old_log.pk).update(timestamp=timezone.now() - timezone.timedelta(days=365 * 6))
    recent_log = AuditLog.objects.create(
        action_type=ActionType.MOCK_LOCATION_DETECTED,
        content_type=old_log.content_type,
        object_id=employee.pk,
    )

    call_command("purge_expired_records", "--confirm", stdout=StringIO())

    assert not AuditLog.objects.filter(pk=old_log.pk).exists()
    assert AuditLog.objects.filter(pk=recent_log.pk).exists()
