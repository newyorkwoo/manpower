"""寫入端：跨 app、非特定業務網域的維運性操作（保存期限清除）。

供 management command（手動操作）與 Celery task（排程）共用，避免兩處各自重複一份
「算出保存期限、刪除逾期紀錄」的邏輯。
"""

from __future__ import annotations

from dataclasses import dataclass
from datetime import date, timedelta

from django.conf import settings
from django.db.models.deletion import ProtectedError
from django.utils import timezone


@dataclass
class PurgeResult:
    punch_cutoff: date
    audit_cutoff: date
    eligible_punch_count: int
    eligible_audit_count: int
    deleted_punch_count: int = 0
    deleted_audit_count: int = 0
    protected_punch_count: int = 0


def purge_expired_records(*, confirm: bool) -> PurgeResult:
    """刪除超過保存期限政策的打卡紀錄與稽核紀錄。打卡紀錄依勞基法第 30 條有至少
    5 年的法定保存義務（見 settings.RETENTION_PUNCH_RECORD_YEARS）。confirm=False
    時只計算筆數不刪除（dry-run），confirm=True 才實際刪除。"""
    from apps.attendance.models import PunchRecord
    from apps.audit.models import AuditLog

    now = timezone.now()
    punch_cutoff = now - timedelta(days=365 * settings.RETENTION_PUNCH_RECORD_YEARS)
    audit_cutoff = now - timedelta(days=365 * settings.RETENTION_AUDIT_LOG_YEARS)

    punch_qs = PunchRecord.objects.filter(timestamp__lt=punch_cutoff)
    audit_qs = AuditLog.objects.filter(timestamp__lt=audit_cutoff)

    result = PurgeResult(
        punch_cutoff=punch_cutoff.date(),
        audit_cutoff=audit_cutoff.date(),
        eligible_punch_count=punch_qs.count(),
        eligible_audit_count=audit_qs.count(),
    )

    if not confirm:
        return result

    try:
        deleted_punch, _ = punch_qs.delete()
    except ProtectedError as exc:
        deleted_punch = 0
        result.protected_punch_count = len(exc.protected_objects)

    deleted_audit, _ = audit_qs.delete()

    result.deleted_punch_count = deleted_punch
    result.deleted_audit_count = deleted_audit
    return result
