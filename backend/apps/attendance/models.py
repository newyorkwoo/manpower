from django.contrib.gis.db import models as gis_models
from django.contrib.postgres.fields import ArrayField
from django.db import models
from django.utils import timezone

from apps.common.models import TimeStampedModel, UUIDModel


class PunchType(models.TextChoices):
    CLOCK_IN = "CLOCK_IN", "上班"
    CLOCK_OUT = "CLOCK_OUT", "下班"


class AnomalyReason(models.TextChoices):
    UNAUTHORIZED_LOCATION = "UNAUTHORIZED_LOCATION", "非授權打卡地點"
    OUT_OF_FENCE = "OUT_OF_FENCE", "超出地理圍籬範圍"
    LOW_GPS_ACCURACY = "LOW_GPS_ACCURACY", "GPS 精度不足"
    UNRECOGNIZED_DEVICE = "UNRECOGNIZED_DEVICE", "裝置未綁定（已達裝置數上限）"
    CLOCK_DRIFT = "CLOCK_DRIFT", "裝置時間與伺服器時間差異過大"
    CROSS_LOCATION = "CROSS_LOCATION", "當日跨地點打卡"


class PunchSource(models.TextChoices):
    REALTIME = "REALTIME", "即時打卡"
    MANUAL_CORRECTION = "MANUAL_CORRECTION", "補打卡"


class PunchRecord(UUIDModel, TimeStampedModel):
    """打卡紀錄一律保留（即使有異常也不拒絕建立），異常僅標記供主管審閱補簽核，
    以符合勞基法第 30 條雇主應備置勞工出勤紀錄的義務。模擬定位偵測是唯一的例外——
    那屬於刻意作弊，直接拒絕不建立紀錄（見 attendance.views.PunchView）。"""

    employee = models.ForeignKey(
        "employees.Employee", on_delete=models.PROTECT, related_name="punch_records", verbose_name="員工"
    )
    location = models.ForeignKey(
        "locations.Location", on_delete=models.PROTECT, related_name="punch_records", verbose_name="打卡地點"
    )
    punch_type = models.CharField("打卡類型", max_length=16, choices=PunchType.choices)

    # 伺服器權威時間：一律以 auto_now_add 為準（代表這筆紀錄何時真正寫入系統），不信任任何客戶端提供的時間，
    # 補打卡核准時也不例外——絕不竄改這個欄位，員工聲稱的實際時間存在 effective_timestamp
    timestamp = models.DateTimeField("紀錄時間", auto_now_add=True, db_index=True)
    effective_timestamp = models.DateTimeField("實際時間（補打卡）", null=True, blank=True)
    source = models.CharField("來源", max_length=32, choices=PunchSource.choices, default=PunchSource.REALTIME)

    point = gis_models.PointField("座標", geography=True, srid=4326)
    gps_accuracy_meters = models.FloatField("GPS 精度（公尺）", null=True, blank=True)
    device_id = models.CharField("裝置代碼", max_length=255)
    # 裝置回報的時間，僅供時鐘漂移比對使用，不作為紀錄時間
    device_timestamp = models.DateTimeField("裝置回報時間", null=True, blank=True)

    is_within_fence = models.BooleanField("在圍籬範圍內")
    is_authorized_location = models.BooleanField("為授權地點")
    anomaly_reasons = ArrayField(
        models.CharField(max_length=32, choices=AnomalyReason.choices),
        default=list,
        blank=True,
        verbose_name="異常原因",
    )
    is_anomaly = models.BooleanField("為異常打卡", default=False, db_index=True)

    # 異常打卡仍保留紀錄（見上方 docstring），但主管需要能「審閱過」以確認已知悉/處理，
    # 不代表異動打卡本身——如需實際改時間，走 PunchCorrectionRequest 補打卡簽核流程。
    is_reviewed = models.BooleanField("已審閱", default=False, db_index=True)
    reviewed_by = models.ForeignKey(
        "accounts.User", on_delete=models.SET_NULL, null=True, blank=True, related_name="+", verbose_name="審閱人"
    )
    reviewed_at = models.DateTimeField("審閱時間", null=True, blank=True)
    review_note = models.TextField("審閱備註", blank=True)

    class Meta:
        verbose_name = "打卡紀錄"
        verbose_name_plural = "打卡紀錄"
        ordering = ["-timestamp"]
        indexes = [
            models.Index(fields=["employee", "timestamp"]),
        ]

    @property
    def effective_at(self):
        """此打卡實際代表的時間點：一般打卡即 timestamp 本身；
        補打卡則是員工聲稱的正確時間（effective_timestamp），供出勤時數等業務邏輯使用。"""
        return self.effective_timestamp or self.timestamp

    def __str__(self):
        return f"{self.employee} {self.punch_type} @ {self.timestamp}"


class DeviceBinding(UUIDModel, TimeStampedModel):
    """員工打卡裝置綁定（最多 2 台作用中裝置，見 attendance.devices.MAX_ACTIVE_DEVICES_PER_EMPLOYEE）。
    換機需管理者於 admin 解綁舊裝置，防止代打卡。"""

    employee = models.ForeignKey(
        "employees.Employee", on_delete=models.CASCADE, related_name="device_bindings", verbose_name="員工"
    )
    device_id = models.CharField("裝置代碼", max_length=255)
    is_active = models.BooleanField("使用中", default=True)
    bound_at = models.DateTimeField("綁定時間", auto_now_add=True)
    unbound_at = models.DateTimeField("解綁時間", null=True, blank=True)
    unbound_by = models.ForeignKey(
        "accounts.User", on_delete=models.SET_NULL, null=True, blank=True, related_name="+", verbose_name="解綁人"
    )

    class Meta:
        verbose_name = "裝置綁定"
        verbose_name_plural = "裝置綁定"
        constraints = [
            models.UniqueConstraint(
                fields=["employee", "device_id"],
                condition=models.Q(is_active=True),
                name="attendance_devicebinding_unique_active_device",
            ),
        ]

    def __str__(self):
        return f"{self.employee} - {self.device_id} ({'active' if self.is_active else 'unbound'})"


class CorrectionAction(models.TextChoices):
    ADD = "ADD", "新增缺漏打卡"
    MODIFY = "MODIFY", "修正既有打卡時間"


class PunchCorrectionRequestStatus(models.TextChoices):
    PENDING = "PENDING", "審核中"
    APPROVED = "APPROVED", "已核准"
    REJECTED = "REJECTED", "已駁回"


class PunchCorrectionRequest(UUIDModel, TimeStampedModel):
    """補打卡申請，走與請假/加班相同的通用簽核引擎；核准後才實際異動 PunchRecord，
    並寫入 AuditLog（誰核准、原值、新值、原因）——這是敏感異動稽核鏈第一次被實際使用的地方。"""

    employee = models.ForeignKey(
        "employees.Employee",
        on_delete=models.CASCADE,
        related_name="punch_correction_requests",
        verbose_name="員工",
    )
    action = models.CharField("類型", max_length=16, choices=CorrectionAction.choices)
    target_punch_record = models.ForeignKey(
        PunchRecord,
        on_delete=models.PROTECT,
        null=True,
        blank=True,
        related_name="correction_requests",
        verbose_name="欲修正之打卡紀錄",
    )
    location = models.ForeignKey(
        "locations.Location", on_delete=models.PROTECT, related_name="+", verbose_name="打卡地點"
    )
    punch_type = models.CharField("打卡類型", max_length=16, choices=PunchType.choices)
    corrected_timestamp = models.DateTimeField("正確時間")
    reason = models.TextField("原因")
    status = models.CharField(
        "狀態",
        max_length=16,
        choices=PunchCorrectionRequestStatus.choices,
        default=PunchCorrectionRequestStatus.PENDING,
    )
    approval_flow = models.OneToOneField(
        "approvals.ApprovalFlow",
        on_delete=models.SET_NULL,
        null=True,
        blank=True,
        related_name="punch_correction_request",
        verbose_name="簽核流程",
    )

    class Meta:
        verbose_name = "補打卡申請"
        verbose_name_plural = "補打卡申請"
        ordering = ["-created_at"]
        indexes = [models.Index(fields=["employee", "status"])]
        constraints = [
            models.CheckConstraint(
                condition=(
                    models.Q(action=CorrectionAction.MODIFY, target_punch_record__isnull=False)
                    | models.Q(action=CorrectionAction.ADD, target_punch_record__isnull=True)
                ),
                name="attendance_correction_target_matches_action",
            ),
        ]

    def on_approved(self, actor=None):
        from django.contrib.contenttypes.models import ContentType

        from apps.audit.models import ActionType, AuditLog

        if self.action == CorrectionAction.ADD:
            old_value = None
            record = PunchRecord.objects.create(
                employee=self.employee,
                location=self.location,
                punch_type=self.punch_type,
                point=self.location.point,
                is_within_fence=True,
                is_authorized_location=True,
                effective_timestamp=self.corrected_timestamp,
                source=PunchSource.MANUAL_CORRECTION,
                device_id="MANUAL_CORRECTION",
            )
            new_value = {
                "punch_record_id": str(record.id),
                "punch_type": record.punch_type,
                "effective_timestamp": self.corrected_timestamp.isoformat(),
                "location": self.location.code,
            }
        else:
            record = self.target_punch_record
            old_value = {"effective_timestamp": record.effective_at.isoformat()}
            record.effective_timestamp = self.corrected_timestamp
            record.source = PunchSource.MANUAL_CORRECTION
            record.save(update_fields=["effective_timestamp", "source"])
            new_value = {"effective_timestamp": self.corrected_timestamp.isoformat()}

        self.status = PunchCorrectionRequestStatus.APPROVED
        self.save(update_fields=["status"])

        AuditLog.objects.create(
            actor=actor,
            action_type=ActionType.MANUAL_PUNCH_CORRECTION,
            content_type=ContentType.objects.get_for_model(PunchRecord),
            object_id=record.id,
            old_value=old_value,
            new_value=new_value,
            reason=self.reason,
        )

    def on_rejected(self, actor=None):
        self.status = PunchCorrectionRequestStatus.REJECTED
        self.save(update_fields=["status"])

    @property
    def approval_summary(self):
        local_time = timezone.localtime(self.corrected_timestamp)
        return (
            f"{self.employee.name} 補打卡申請：{self.get_action_display()} "
            f"{self.get_punch_type_display()} @ {local_time:%Y-%m-%d %H:%M}"
        )

    def __str__(self):
        return f"{self.employee} {self.action} {self.corrected_timestamp}"
