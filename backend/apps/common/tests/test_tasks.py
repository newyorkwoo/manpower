import pytest
from django.conf import settings
from django.utils import timezone

from apps.attendance.tests.factories import PunchRecordFactory
from apps.common.tasks import ping, purge_expired_records_task


def test_ping_task_runs_synchronously_and_returns_pong():
    result = ping.apply()
    assert result.get() == "pong"


@pytest.mark.django_db
def test_purge_expired_records_task_deletes_only_expired_punch_records():
    old_record = PunchRecordFactory()
    old_record.__class__.objects.filter(pk=old_record.pk).update(
        timestamp=timezone.now() - timezone.timedelta(days=365 * 6 + 1)
    )
    recent_record = PunchRecordFactory()

    result = purge_expired_records_task.apply().get()

    assert result["deleted_punch_count"] == 1
    assert not old_record.__class__.objects.filter(pk=old_record.pk).exists()
    assert old_record.__class__.objects.filter(pk=recent_record.pk).exists()


def test_beat_schedule_registers_purge_and_annual_leave_sync_tasks():
    task_names = {entry["task"] for entry in settings.CELERY_BEAT_SCHEDULE.values()}

    assert "common.purge_expired_records" in task_names
    assert "leave.sync_annual_leave_balances" in task_names
