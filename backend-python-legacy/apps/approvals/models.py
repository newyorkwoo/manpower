from django.contrib.contenttypes.fields import GenericForeignKey
from django.contrib.contenttypes.models import ContentType
from django.db import models

from apps.common.models import EffectiveDateModel, TimeStampedModel, UUIDModel


class ApprovalStatus(models.TextChoices):
    PENDING = "PENDING", "審核中"
    APPROVED = "APPROVED", "已核准"
    REJECTED = "REJECTED", "已駁回"


class ApprovalFlow(UUIDModel, TimeStampedModel):
    """通用簽核流程，透過 GenericForeignKey 指向任何需要簽核的申請物件
    （請假、加班，未來的補打卡申請也共用同一套引擎）。"""

    content_type = models.ForeignKey(ContentType, on_delete=models.PROTECT, verbose_name="申請類型")
    object_id = models.UUIDField("申請 ID")
    target = GenericForeignKey("content_type", "object_id")

    status = models.CharField(
        "狀態", max_length=16, choices=ApprovalStatus.choices, default=ApprovalStatus.PENDING
    )
    submitted_by = models.ForeignKey(
        "accounts.User", on_delete=models.PROTECT, related_name="+", verbose_name="申請人"
    )
    submitted_at = models.DateTimeField("送出時間", auto_now_add=True)

    class Meta:
        verbose_name = "簽核流程"
        verbose_name_plural = "簽核流程"
        indexes = [
            models.Index(fields=["content_type", "object_id"]),
        ]

    def __str__(self):
        return f"ApprovalFlow({self.target}) - {self.status}"


class ApprovalStepStatus(models.TextChoices):
    PENDING = "PENDING", "待簽核"
    APPROVED = "APPROVED", "已核准"
    REJECTED = "REJECTED", "已駁回"


class ApprovalStep(UUIDModel, TimeStampedModel):
    approval_flow = models.ForeignKey(
        ApprovalFlow, on_delete=models.CASCADE, related_name="steps", verbose_name="簽核流程"
    )
    step_order = models.PositiveIntegerField("順序", default=1)
    approver = models.ForeignKey(
        "accounts.User", on_delete=models.PROTECT, related_name="approval_steps", verbose_name="核准人"
    )
    # 若此步驟實際由代理人簽核，記錄原本應簽核的主管，供追溯
    delegated_from = models.ForeignKey(
        "accounts.User", on_delete=models.SET_NULL, null=True, blank=True, related_name="+", verbose_name="原核准人（代理時）"
    )
    status = models.CharField(
        "狀態", max_length=16, choices=ApprovalStepStatus.choices, default=ApprovalStepStatus.PENDING
    )
    acted_at = models.DateTimeField("處理時間", null=True, blank=True)
    comment = models.TextField("簽核意見", blank=True)

    class Meta:
        verbose_name = "簽核步驟"
        verbose_name_plural = "簽核步驟"
        ordering = ["step_order"]
        constraints = [
            models.UniqueConstraint(fields=["approval_flow", "step_order"], name="approvals_step_unique_order"),
        ]

    def __str__(self):
        return f"Step {self.step_order} - {self.approver} ({self.status})"


class ApproverDelegation(EffectiveDateModel):
    """主管請假等情境下指定代理人簽核，僅在 effective_from/to 期間內生效。"""

    delegator = models.ForeignKey(
        "accounts.User", on_delete=models.CASCADE, related_name="delegations_given", verbose_name="原核准人"
    )
    delegate = models.ForeignKey(
        "accounts.User", on_delete=models.CASCADE, related_name="delegations_received", verbose_name="代理人"
    )
    reason = models.TextField("原因", blank=True)

    class Meta(EffectiveDateModel.Meta):
        verbose_name = "簽核代理"
        verbose_name_plural = "簽核代理"

    def __str__(self):
        return f"{self.delegator} -> {self.delegate}"
