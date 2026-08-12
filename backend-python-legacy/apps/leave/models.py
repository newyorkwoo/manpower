from decimal import Decimal

from django.db import models
from django.db.models import F, Q

from apps.common.fields import EncryptedTextField
from apps.common.models import TimeStampedModel, UUIDModel
from apps.compliance.overtime_pay import DayType, overtime_pay_multiplier_breakdown


class LeaveType(UUIDModel, TimeStampedModel):
    """假別主檔。實際依年資自動核發天數的公式屬於第 7 階段法遵規則引擎範疇，
    這裡先提供假別設定 + LeaveBalance 手動/後續自動核發的容器。"""

    code = models.CharField("代碼", max_length=32, unique=True)
    name = models.CharField("名稱", max_length=255)
    is_paid = models.BooleanField("給薪", default=True)
    requires_approval = models.BooleanField("需簽核", default=True)
    is_active = models.BooleanField("啟用中", default=True)

    class Meta:
        verbose_name = "假別"
        verbose_name_plural = "假別"
        ordering = ["code"]

    def __str__(self):
        return f"{self.code} {self.name}"


class LeaveBalance(UUIDModel, TimeStampedModel):
    employee = models.ForeignKey(
        "employees.Employee", on_delete=models.CASCADE, related_name="leave_balances", verbose_name="員工"
    )
    leave_type = models.ForeignKey(
        LeaveType, on_delete=models.PROTECT, related_name="balances", verbose_name="假別"
    )
    period_start = models.DateField("期間起")
    period_end = models.DateField("期間迄")
    granted_days = models.DecimalField("核發天數", max_digits=5, decimal_places=2)
    used_days = models.DecimalField("已用天數", max_digits=5, decimal_places=2, default=0)

    class Meta:
        verbose_name = "假別餘額"
        verbose_name_plural = "假別餘額"
        constraints = [
            models.UniqueConstraint(
                fields=["employee", "leave_type", "period_start"], name="leave_balance_unique_period"
            ),
            models.CheckConstraint(condition=Q(period_end__gte=F("period_start")), name="leave_balance_period_valid"),
        ]

    @property
    def remaining_days(self):
        return self.granted_days - self.used_days

    def __str__(self):
        return f"{self.employee} {self.leave_type} {self.period_start}~{self.period_end}"


class LeaveRequestStatus(models.TextChoices):
    PENDING = "PENDING", "審核中"
    APPROVED = "APPROVED", "已核准"
    REJECTED = "REJECTED", "已駁回"


class LeaveRequest(UUIDModel, TimeStampedModel):
    employee = models.ForeignKey(
        "employees.Employee", on_delete=models.CASCADE, related_name="leave_requests", verbose_name="員工"
    )
    leave_type = models.ForeignKey(LeaveType, on_delete=models.PROTECT, related_name="requests", verbose_name="假別")
    start_date = models.DateField("起始日期")
    end_date = models.DateField("結束日期")
    # 送出時由 start_date/end_date 自動試算（扣除例假、休息日、國定假日），不接受人工輸入覆蓋
    days = models.DecimalField("天數", max_digits=5, decimal_places=2, editable=False)
    # 事由可能含病假/公傷病假等健康相關資訊（個資法 §6 特種個資），資料庫層加密存儲
    reason = EncryptedTextField("事由", blank=True, default="")
    status = models.CharField(
        "狀態", max_length=16, choices=LeaveRequestStatus.choices, default=LeaveRequestStatus.PENDING
    )
    approval_flow = models.OneToOneField(
        "approvals.ApprovalFlow",
        on_delete=models.SET_NULL,
        null=True,
        blank=True,
        related_name="leave_request",
        verbose_name="簽核流程",
    )

    class Meta:
        verbose_name = "請假申請"
        verbose_name_plural = "請假申請"
        ordering = ["-created_at"]
        indexes = [models.Index(fields=["employee", "status"])]
        constraints = [
            models.CheckConstraint(condition=Q(end_date__gte=F("start_date")), name="leave_request_date_range_valid"),
        ]

    def save(self, *args, **kwargs):
        # lazy import 避免循環 import：apps.leave.services 在模組層級 import 這個
        # models 模組（services 操作 model 是預期方向），models 只在方法內部
        # 才需要用到 services 的計算函式，dodge 掉 import 時的循環依賴。
        from apps.leave.services import count_leave_days

        self.days = Decimal(count_leave_days(self.start_date, self.end_date, self.employee.legal_entity_id))
        super().save(*args, **kwargs)

    def on_approved(self, actor=None):
        # 實際的餘額檢查+扣除邏輯搬到 apps.leave.services.approve_leave_request，
        # 這裡只保留委派（apps.approvals 透過 apps.common.protocols.Approvable
        # 呼叫 on_approved，這個方法本身必須留在模型上）。
        from apps.leave.services import approve_leave_request

        approve_leave_request(leave_request=self, actor=actor)

    def on_rejected(self, actor=None):
        from apps.leave.services import reject_leave_request

        reject_leave_request(leave_request=self, actor=actor)

    @property
    def approval_levels_required(self):
        return 1

    @property
    def approval_summary(self):
        return f"{self.employee.name} 請假申請：{self.leave_type.name} {self.start_date}~{self.end_date}（{self.days} 天）"

    def __str__(self):
        return f"{self.employee} {self.leave_type} {self.start_date}~{self.end_date}"


class OvertimeRequestStatus(models.TextChoices):
    PENDING = "PENDING", "審核中"
    APPROVED = "APPROVED", "已核准"
    REJECTED = "REJECTED", "已駁回"


class OvertimeRequest(UUIDModel, TimeStampedModel):
    employee = models.ForeignKey(
        "employees.Employee", on_delete=models.CASCADE, related_name="overtime_requests", verbose_name="員工"
    )
    date = models.DateField("日期")
    start_time = models.TimeField("開始時間")
    end_time = models.TimeField("結束時間")
    hours = models.DecimalField("時數", max_digits=4, decimal_places=2)
    day_type = models.CharField("日別", max_length=16, choices=DayType.choices)
    # 依勞基法第24/39條最低標準計算的費率級距，送出當下就地計算並存檔（如同薪資快照，
    # 不隨後續法規調整而變動，避免既有申請的費率被悄悄改變）
    pay_multiplier_breakdown = models.JSONField("費率級距明細", default=list, blank=True)
    total_pay_multiplier = models.DecimalField(
        "加總費率倍數", max_digits=6, decimal_places=3, null=True, blank=True
    )
    reason = models.TextField("原因", blank=True)
    status = models.CharField(
        "狀態", max_length=16, choices=OvertimeRequestStatus.choices, default=OvertimeRequestStatus.PENDING
    )
    approval_flow = models.OneToOneField(
        "approvals.ApprovalFlow",
        on_delete=models.SET_NULL,
        null=True,
        blank=True,
        related_name="overtime_request",
        verbose_name="簽核流程",
    )

    class Meta:
        verbose_name = "加班申請"
        verbose_name_plural = "加班申請"
        ordering = ["-created_at"]
        indexes = [models.Index(fields=["employee", "status"])]
        constraints = [
            models.CheckConstraint(condition=Q(end_time__gt=F("start_time")), name="overtime_request_time_range_valid"),
        ]

    def save(self, *args, **kwargs):
        # multiplier 是除不盡的分數（如 4/3），四捨五入至小數點後3位存檔，
        # 保留稽核可讀性；精確計算需要時可直接由 overtime_pay 模組重新推算。
        quantum = Decimal("0.001")
        breakdown = overtime_pay_multiplier_breakdown(self.hours, self.day_type)
        self.pay_multiplier_breakdown = [
            {"hours": str(item["hours"]), "multiplier": str(item["multiplier"].quantize(quantum))}
            for item in breakdown
        ]
        total = sum((item["hours"] * item["multiplier"] for item in breakdown), Decimal("0"))
        self.total_pay_multiplier = total.quantize(quantum)
        super().save(*args, **kwargs)

    def on_approved(self, actor=None):
        self.status = OvertimeRequestStatus.APPROVED
        self.save(update_fields=["status"])

    def on_rejected(self, actor=None):
        self.status = OvertimeRequestStatus.REJECTED
        self.save(update_fields=["status"])

    @property
    def approval_levels_required(self):
        return 1

    @property
    def approval_summary(self):
        return (
            f"{self.employee.name} 加班申請：{self.date} {self.start_time}~{self.end_time}"
            f"（{self.hours} 小時，{self.get_day_type_display()}）"
        )

    def __str__(self):
        return f"{self.employee} {self.date} {self.start_time}-{self.end_time}"
