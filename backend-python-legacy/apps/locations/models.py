from django.contrib.gis.db import models as gis_models
from django.contrib.postgres.fields import ArrayField
from django.core.validators import MaxValueValidator, MinValueValidator
from django.db import models
from django.db.models import Q

from apps.common.models import EffectiveDateModel


class FenceType(models.TextChoices):
    CIRCLE = "CIRCLE", "圓形"
    POLYGON = "POLYGON", "多邊形"


class AuxLogic(models.TextChoices):
    AND = "AND", "AND（需同時符合）"
    OR = "OR", "OR（符合其一即可）"


class Location(EffectiveDateModel):
    code = models.CharField("代碼", max_length=32, unique=True)
    name = models.CharField("名稱", max_length=255)
    legal_entity = models.ForeignKey(
        "organizations.LegalEntity", on_delete=models.PROTECT, related_name="locations", verbose_name="所屬法人"
    )
    address = models.CharField("地址", max_length=255, blank=True)

    # geography=True: ST_DWithin 等距離運算直接以公尺為單位，不用手動轉投影座標系
    point = gis_models.PointField("座標", geography=True, srid=4326)

    fence_type = models.CharField("圍籬類型", max_length=16, choices=FenceType.choices)
    fence_radius_meters = models.PositiveIntegerField(
        "圍籬半徑（公尺）", null=True, blank=True, validators=[MinValueValidator(50), MaxValueValidator(200)]
    )
    fence_polygon = gis_models.PolygonField("圍籬多邊形", geography=True, srid=4326, null=True, blank=True)

    aux_verification_required = models.BooleanField("需要輔助驗證", default=False)
    aux_logic = models.CharField("輔助驗證邏輯", max_length=8, choices=AuxLogic.choices, null=True, blank=True)
    wifi_bssid_whitelist = ArrayField(
        models.CharField(max_length=17), default=list, blank=True, verbose_name="Wifi BSSID 白名單"
    )
    ip_whitelist = ArrayField(models.CharField(max_length=64), default=list, blank=True, verbose_name="IP 白名單")
    nfc_tag_id = models.CharField("NFC 標籤代碼", max_length=64, null=True, blank=True)
    qr_code_enabled = models.BooleanField("啟用 QR Code 打卡", default=False)

    is_active = models.BooleanField("啟用中", default=True)

    class Meta(EffectiveDateModel.Meta):
        verbose_name = "打卡地點"
        verbose_name_plural = "打卡地點"
        constraints = EffectiveDateModel.Meta.constraints + [
            models.CheckConstraint(
                condition=(
                    Q(fence_type=FenceType.CIRCLE, fence_radius_meters__isnull=False, fence_polygon__isnull=True)
                    | Q(fence_type=FenceType.POLYGON, fence_radius_meters__isnull=True, fence_polygon__isnull=False)
                ),
                name="locations_location_fence_consistency",
            ),
            models.CheckConstraint(
                condition=(
                    Q(aux_verification_required=False, aux_logic__isnull=True)
                    | Q(aux_verification_required=True, aux_logic__isnull=False)
                ),
                name="locations_location_aux_logic_consistency",
            ),
        ]
        ordering = ["code"]

    def __str__(self):
        return f"{self.code} {self.name}"


class PermissionSource(models.TextChoices):
    INDIVIDUAL = "INDIVIDUAL", "個人"
    DEPARTMENT = "DEPARTMENT", "部門"
    JOB_GROUP = "JOB_GROUP", "職務群組"


class GrantType(models.TextChoices):
    GRANT = "GRANT", "授予"
    REVOKE = "REVOKE", "撤銷"


class LocationGroupPermission(EffectiveDateModel):
    """系統管理者實際編輯的群組授權來源（部門/職務群組 -> 地點）。

    刻意不做成「異動時展開成逐員工 EmployeeLocationPermission 紀錄」的實體化設計
    （rewrite 前的版本文件曾經這樣描述，但從未真的實作，等同死資料）：要materialize
    群組授權，需要額外追蹤部門異動、職務群組異動來避免資料漂移，換來的好處只是把
    查詢時的 join 換成寫入時的同步成本。查詢時直接解析（見
    apps.locations.geofencing.authorized_locations_queryset）已經是索引 FK 查詢，
    成本很低，不需要這層複雜度。"""

    department = models.ForeignKey(
        "organizations.Department",
        on_delete=models.CASCADE,
        null=True,
        blank=True,
        related_name="location_grants",
        verbose_name="部門",
    )
    job_group = models.ForeignKey(
        "organizations.JobGroup",
        on_delete=models.CASCADE,
        null=True,
        blank=True,
        related_name="location_grants",
        verbose_name="職務群組",
    )
    location = models.ForeignKey(
        Location, on_delete=models.CASCADE, related_name="group_permissions", verbose_name="打卡地點"
    )
    granted_by = models.ForeignKey(
        "accounts.User", on_delete=models.SET_NULL, null=True, blank=True, related_name="+", verbose_name="授權人"
    )
    granted_at = models.DateTimeField("授權時間", auto_now_add=True)

    class Meta(EffectiveDateModel.Meta):
        verbose_name = "群組打卡地點授權"
        verbose_name_plural = "群組打卡地點授權"
        constraints = EffectiveDateModel.Meta.constraints + [
            models.CheckConstraint(
                condition=(
                    Q(department__isnull=False, job_group__isnull=True)
                    | Q(department__isnull=True, job_group__isnull=False)
                ),
                name="locations_locationgrouppermission_target_xor",
            ),
        ]

    def __str__(self):
        target = self.department or self.job_group
        return f"{target} -> {self.location}"


class EmployeeLocationPermission(EffectiveDateModel):
    """打卡當下查詢用的實體化表：群組授權展開成逐員工紀錄 + 個人授權可加可減（grant_type）。"""

    employee = models.ForeignKey(
        "employees.Employee", on_delete=models.CASCADE, related_name="location_permissions", verbose_name="員工"
    )
    location = models.ForeignKey(
        Location, on_delete=models.CASCADE, related_name="employee_permissions", verbose_name="打卡地點"
    )
    is_primary = models.BooleanField("主要地點", default=False)
    permission_source = models.CharField("授權來源", max_length=16, choices=PermissionSource.choices)
    grant_type = models.CharField("授權類型", max_length=8, choices=GrantType.choices, default=GrantType.GRANT)
    source_group_permission = models.ForeignKey(
        LocationGroupPermission,
        on_delete=models.SET_NULL,
        null=True,
        blank=True,
        related_name="expanded_permissions",
        verbose_name="來源群組授權",
    )
    granted_by = models.ForeignKey(
        "accounts.User", on_delete=models.SET_NULL, null=True, blank=True, related_name="+", verbose_name="授權人"
    )
    granted_at = models.DateTimeField("授權時間", auto_now_add=True)

    class Meta(EffectiveDateModel.Meta):
        verbose_name = "員工打卡地點授權"
        verbose_name_plural = "員工打卡地點授權"
        indexes = [
            models.Index(fields=["employee", "location"]),
        ]

    def __str__(self):
        return f"{self.employee} @ {self.location} ({self.grant_type})"
