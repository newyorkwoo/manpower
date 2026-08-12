from celery import shared_task

from apps.common.services import purge_expired_records


@shared_task(name="common.ping")
def ping():
    """Phase 0 骨架驗證任務，確認 worker/beat/broker 三者能正常串起來。"""
    return "pong"


@shared_task(name="common.purge_expired_records")
def purge_expired_records_task():
    result = purge_expired_records(confirm=True)
    return {
        "deleted_punch_count": result.deleted_punch_count,
        "deleted_audit_count": result.deleted_audit_count,
        "protected_punch_count": result.protected_punch_count,
    }
