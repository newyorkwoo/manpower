"""稽核紀錄的單一寫入入口。

過去 Admin 端的敏感操作（角色授權、打卡地點授權異動、特休餘額調整）都會透過
apps.audit.admin_mixins.AuditedAdminMixin 留痕，但同樣的操作若改走 DRF API
（例如 EmployeeLocationPermissionViewSet.perform_create、補打卡核准）完全沒有
對應的稽核紀錄——同一份資料視操作介面而定，合規覆蓋率不一致。把寫入邏輯集中到
這個函式，AuditedAdminMixin 與各 app 的 services.py 都呼叫它，往後任何一側
新增敏感操作只要記得呼叫這一個函式，就不會再有 Admin/API 兩側分岔的風險。
"""

from __future__ import annotations

from typing import Any

from django.contrib.contenttypes.models import ContentType

from apps.audit.models import AuditLog


def record_audit_event(
    *,
    actor,
    action: str,
    target,
    before: dict[str, Any] | None = None,
    after: dict[str, Any] | None = None,
    reason: str = "",
    request=None,
) -> AuditLog:
    ip_address = None
    user_agent = ""
    if request is not None:
        ip_address = request.META.get("REMOTE_ADDR")
        user_agent = request.META.get("HTTP_USER_AGENT", "")

    return AuditLog.objects.create(
        actor=actor,
        action_type=action,
        content_type=ContentType.objects.get_for_model(type(target)),
        object_id=target.pk,
        old_value=before,
        new_value=after,
        reason=reason,
        ip_address=ip_address,
        user_agent=user_agent,
    )
