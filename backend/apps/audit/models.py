from django.contrib.contenttypes.fields import GenericForeignKey
from django.contrib.contenttypes.models import ContentType
from django.db import models

from apps.common.models import UUIDModel


class ActionType(models.TextChoices):
    MANUAL_PUNCH_CORRECTION = "MANUAL_PUNCH_CORRECTION", "補打卡"
    LEAVE_BALANCE_ADJUSTMENT = "LEAVE_BALANCE_ADJUSTMENT", "特休餘額調整"
    ROLE_ASSIGNMENT_CHANGE = "ROLE_ASSIGNMENT_CHANGE", "角色權限異動"
    LOCATION_PERMISSION_CHANGE = "LOCATION_PERMISSION_CHANGE", "打卡地點授權異動"
    MOCK_LOCATION_DETECTED = "MOCK_LOCATION_DETECTED", "偵測到模擬定位"
    ANOMALY_REVIEWED = "ANOMALY_REVIEWED", "異常打卡已審閱"
    DATA_SUBJECT_REQUEST_RESOLVED = "DATA_SUBJECT_REQUEST_RESOLVED", "當事人權利請求已處理"
    DATA_EXPORT = "DATA_EXPORT", "個人資料匯出"


class AuditLog(UUIDModel):
    """附加式（append-only）稽核日誌，用 GenericForeignKey 讓任何模型的敏感異動
    都能寫進同一份表，以利跨模型的合規報表查詢（例如「某主管 Q1 所有敏感異動」）。"""

    timestamp = models.DateTimeField("時間", auto_now_add=True, db_index=True)
    actor = models.ForeignKey(
        "accounts.User", on_delete=models.SET_NULL, null=True, blank=True, related_name="+", verbose_name="操作人"
    )
    action_type = models.CharField("動作類型", max_length=32, choices=ActionType.choices)
    content_type = models.ForeignKey(ContentType, on_delete=models.PROTECT, verbose_name="對象類型")
    object_id = models.UUIDField("對象 ID")
    target = GenericForeignKey("content_type", "object_id")
    old_value = models.JSONField("異動前", null=True, blank=True)
    new_value = models.JSONField("異動後", null=True, blank=True)
    reason = models.TextField("原因", blank=True)
    ip_address = models.GenericIPAddressField("IP 位址", null=True, blank=True)
    user_agent = models.TextField("User Agent", blank=True)

    class Meta:
        verbose_name = "稽核紀錄"
        verbose_name_plural = "稽核紀錄"
        indexes = [
            models.Index(fields=["content_type", "object_id"]),
        ]
        ordering = ["-timestamp"]

    def __str__(self):
        return f"{self.action_type} @ {self.timestamp}"
