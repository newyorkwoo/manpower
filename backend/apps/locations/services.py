"""寫入端：地點與地點授權的範圍驗證、稽核紀錄。

過去 `LocationSerializer.validate_legal_entity`／`EmployeeLocationPermissionSerializer.
validate` 直接在 serializer 內嵌範圍檢查，這裡把它們搬成獨立、不依賴 DRF 的函式
（serializers.py 只負責把 LocationScopeError 轉成 serializers.ValidationError），
讓範圍規則之後也能被 Admin 或其他呼叫端重用，而不是被綁死在 DRF serializer 裡。

另外，`EmployeeLocationPermissionViewSet` 過去透過 API 建立/修改/刪除授權完全不會
寫入 AuditLog，儘管 Admin 端的等價操作（AuditedAdminMixin）會——這是
apps.common.audit.record_audit_event 存在的直接理由之一，這裡補上。
"""

from __future__ import annotations

from apps.accounts.selectors import admin_legal_entity_scope, visible_employees_queryset, visible_locations_queryset
from apps.audit.models import ActionType
from apps.common.audit import record_audit_event


class LocationScopeError(Exception):
    """範圍驗證失敗。攜帶的 detail 可以是字串或 dict，供呼叫端（serializer）
    直接轉成 rest_framework.serializers.ValidationError 的 detail。"""

    def __init__(self, detail):
        self.detail = detail
        super().__init__(str(detail))


def validate_location_legal_entity_scope(user, legal_entity):
    unrestricted, legal_entity_ids = admin_legal_entity_scope(user)
    if not unrestricted and legal_entity.id not in legal_entity_ids:
        raise LocationScopeError("您沒有權限在此法人底下建立/修改打卡地點。")


def validate_employee_location_permission_scope(user, *, employee=None, location=None):
    errors = {}
    if employee is not None and not visible_employees_queryset(user).filter(pk=employee.pk).exists():
        errors["employee"] = "您沒有權限管理此員工的打卡地點授權。"
    if location is not None and not visible_locations_queryset(user).filter(pk=location.pk).exists():
        errors["location"] = "您沒有權限管理此打卡地點的授權。"
    if errors:
        raise LocationScopeError(errors)


def record_location_permission_change(*, actor, permission, reason, request=None):
    return record_audit_event(
        actor=actor,
        action=ActionType.LOCATION_PERMISSION_CHANGE,
        target=permission,
        after={
            "employee": str(permission.employee_id),
            "location": str(permission.location_id),
            "permission_source": permission.permission_source,
            "grant_type": permission.grant_type,
            "is_primary": str(permission.is_primary),
        },
        reason=reason,
        request=request,
    )
