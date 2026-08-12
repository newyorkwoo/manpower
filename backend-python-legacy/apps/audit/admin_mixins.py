from django.contrib.contenttypes.models import ContentType

from apps.audit.models import AuditLog


class AuditedAdminMixin:
    """新增/修改/刪除時寫入 AuditLog。這些 Admin 管理的是「誰能存取誰的個資」
    （角色授權、打卡地點授權、特休餘額），異動本身就是需要留痕的敏感操作
    （見個資法施行細則 §12 稽核機制；對應落差分析 D-2）。"""

    audit_action_type = None

    def _snapshot(self, obj):
        if obj is None:
            return None
        return {f.name: str(getattr(obj, f.name)) for f in obj._meta.fields if f.name != "id"}

    def save_model(self, request, obj, form, change):
        old_value = self._snapshot(self.model.objects.filter(pk=obj.pk).first()) if change else None
        super().save_model(request, obj, form, change)
        AuditLog.objects.create(
            actor=request.user,
            action_type=self.audit_action_type,
            content_type=ContentType.objects.get_for_model(self.model),
            object_id=obj.pk,
            old_value=old_value,
            new_value=self._snapshot(obj),
            reason=f"Django Admin{'修改' if change else '新增'}",
        )

    def delete_model(self, request, obj):
        old_value = self._snapshot(obj)
        object_id = obj.pk
        super().delete_model(request, obj)
        AuditLog.objects.create(
            actor=request.user,
            action_type=self.audit_action_type,
            content_type=ContentType.objects.get_for_model(self.model),
            object_id=object_id,
            old_value=old_value,
            new_value=None,
            reason="Django Admin 刪除",
        )
