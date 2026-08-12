from django.db import models

from apps.common.fields import EncryptedTextField
from apps.common.models import TimeStampedModel, UUIDModel


class Holiday(UUIDModel, TimeStampedModel):
    """各法人的國定假日曆，系統管理者維護，不在程式碼中硬編日期
    （政府公告假日每年會變動，且可能有補班/補假調整）。"""

    legal_entity = models.ForeignKey(
        "organizations.LegalEntity", on_delete=models.CASCADE, related_name="holidays", verbose_name="所屬法人"
    )
    date = models.DateField("日期")
    name = models.CharField("假日名稱", max_length=255)
    is_active = models.BooleanField("啟用中", default=True)

    class Meta:
        verbose_name = "國定假日"
        verbose_name_plural = "國定假日"
        ordering = ["date"]
        constraints = [
            models.UniqueConstraint(fields=["legal_entity", "date"], name="compliance_holiday_unique_date"),
        ]

    def __str__(self):
        return f"{self.date} {self.name}"


class DataSubjectRequestType(models.TextChoices):
    ACCESS = "ACCESS", "查詢／閱覽"
    COPY = "COPY", "複製"
    CORRECTION = "CORRECTION", "補充／更正"
    STOP_PROCESSING = "STOP_PROCESSING", "停止蒐集／處理／利用"
    DELETION = "DELETION", "刪除"


class DataSubjectRequestStatus(models.TextChoices):
    PENDING = "PENDING", "受理中"
    IN_PROGRESS = "IN_PROGRESS", "處理中"
    RESOLVED = "RESOLVED", "已完成"
    REJECTED = "REJECTED", "無法受理"


class DataSubjectRequest(UUIDModel, TimeStampedModel):
    """個資法 §3、§11 當事人權利（查詢／閱覽／複製／補充／更正／停止蒐集處理利用／刪除）
    的自助申請入口。實際處理（尤其刪除——需與勞基法 §30 等法定保存義務對照判斷）
    由 HR／個資保護專責人員於後台受理，本模型只負責讓請求「進得來、有留痕」。"""

    employee = models.ForeignKey(
        "employees.Employee", on_delete=models.CASCADE, related_name="data_subject_requests", verbose_name="員工"
    )
    request_type = models.CharField("請求類型", max_length=20, choices=DataSubjectRequestType.choices)
    detail = EncryptedTextField("說明", blank=True, default="")
    status = models.CharField(
        "狀態", max_length=16, choices=DataSubjectRequestStatus.choices, default=DataSubjectRequestStatus.PENDING
    )
    resolved_by = models.ForeignKey(
        "accounts.User", on_delete=models.SET_NULL, null=True, blank=True, related_name="+", verbose_name="處理人"
    )
    resolved_at = models.DateTimeField("處理時間", null=True, blank=True)
    resolution_note = models.TextField("處理結果", blank=True)

    class Meta:
        verbose_name = "個資權利請求"
        verbose_name_plural = "個資權利請求"
        ordering = ["-created_at"]
        indexes = [models.Index(fields=["employee", "status"])]

    def __str__(self):
        return f"{self.employee} {self.get_request_type_display()} ({self.status})"
