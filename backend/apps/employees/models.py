from django.db import models

from apps.common.fields import EncryptedCharField
from apps.common.models import TimeStampedModel, UUIDModel


class EmploymentStatus(models.TextChoices):
    ACTIVE = "ACTIVE", "在職"
    ON_LEAVE = "ON_LEAVE", "留職停薪"
    TERMINATED = "TERMINATED", "離職"
    SUSPENDED = "SUSPENDED", "停職"


class Employee(UUIDModel, TimeStampedModel):
    user = models.OneToOneField(
        "accounts.User",
        on_delete=models.SET_NULL,
        null=True,
        blank=True,
        related_name="employee",
        verbose_name="登入帳號",
    )
    employee_no = models.CharField("員工編號", max_length=32, unique=True)
    legal_entity = models.ForeignKey(
        "organizations.LegalEntity", on_delete=models.PROTECT, related_name="employees", verbose_name="所屬法人"
    )
    department = models.ForeignKey(
        "organizations.Department", on_delete=models.PROTECT, related_name="employees", verbose_name="部門"
    )
    job_group = models.ForeignKey(
        "organizations.JobGroup",
        on_delete=models.SET_NULL,
        null=True,
        blank=True,
        related_name="employees",
        verbose_name="職務群組",
    )
    manager = models.ForeignKey(
        "self",
        on_delete=models.SET_NULL,
        null=True,
        blank=True,
        related_name="direct_reports",
        verbose_name="直屬主管",
    )
    name = models.CharField("姓名", max_length=255)
    # 身分證字號使用 Fernet 加密於資料庫層儲存；加密為非確定性（每次加密結果不同），
    # 因此不對此欄位加 unique 約束，唯一性檢查需在應用層對明文比對。
    national_id = EncryptedCharField("身分證字號", max_length=10)
    hire_date = models.DateField("到職日")
    termination_date = models.DateField("離職日", null=True, blank=True)
    employment_status = models.CharField(
        "在職狀態", max_length=16, choices=EmploymentStatus.choices, default=EmploymentStatus.ACTIVE
    )
    is_active = models.BooleanField("啟用中", default=True)

    class Meta:
        verbose_name = "員工"
        verbose_name_plural = "員工"
        ordering = ["employee_no"]
        indexes = [
            models.Index(fields=["department"]),
            models.Index(fields=["employment_status"]),
        ]

    def __str__(self):
        return f"{self.employee_no} {self.name}"
