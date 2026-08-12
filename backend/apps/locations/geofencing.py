from dataclasses import dataclass

from django.contrib.gis.measure import D

from apps.locations.models import EmployeeLocationPermission, FenceType, GrantType, Location, PermissionSource


def is_point_within_fence(location: Location, point) -> bool:
    if location.fence_type == FenceType.CIRCLE:
        return Location.objects.filter(
            pk=location.pk, point__dwithin=(point, D(m=location.fence_radius_meters))
        ).exists()
    return Location.objects.filter(pk=location.pk, fence_polygon__covers=point).exists()


def authorized_locations_queryset(employee, as_of=None):
    """回傳員工目前有效打卡權限的地點清單，供員工打卡畫面選擇地點使用。這是
    「群組授權為底、個人授權可加可減」規則的唯一實作（見下方 has_active_location_permission
    的說明——過去這條規則被兩份邏輯各自實作一次，可能因為修改其中一份而互相矛盾，
    現在只有這一份，任何呼叫端都保證看到一致的結果）：
    - 有作用中的個人（INDIVIDUAL）紀錄時，以該紀錄的 grant_type 為準
      （REVOKE 覆蓋群組授權；GRANT 即使沒有群組授權也放行）
    - 沒有個人紀錄時，退回群組授權（DEPARTMENT/JOB_GROUP 來源、grant_type=GRANT）判斷
    """
    permissions = EmployeeLocationPermission.objects.active(as_of=as_of).filter(employee=employee)

    by_location = {}
    for permission in permissions:
        by_location.setdefault(permission.location_id, []).append(permission)

    authorized_location_ids = []
    for location_id, location_permissions in by_location.items():
        individual = max(
            (p for p in location_permissions if p.permission_source == PermissionSource.INDIVIDUAL),
            key=lambda p: p.granted_at,
            default=None,
        )
        if individual is not None:
            if individual.grant_type == GrantType.GRANT:
                authorized_location_ids.append(location_id)
            continue
        if any(
            p.grant_type == GrantType.GRANT and p.permission_source in (PermissionSource.DEPARTMENT, PermissionSource.JOB_GROUP)
            for p in location_permissions
        ):
            authorized_location_ids.append(location_id)

    return Location.objects.filter(id__in=authorized_location_ids, is_active=True)


def has_active_location_permission(employee, location, as_of=None) -> bool:
    """單一地點的授權判斷，委派給 authorized_locations_queryset 以確保兩者
    套用完全相同的規則（過去各自實作一次：這裡是逐地點的 DB 查詢、那裡是
    整批在 Python 端分組計算，兩份邏輯完全相同但分開維護，修改其中一份時
    容易忘記同步更新另一份）。打卡當下通常只需要判斷一個地點，換來的
    Python 端多餘計算可忽略不計。"""
    return authorized_locations_queryset(employee, as_of=as_of).filter(pk=location.pk).exists()


@dataclass
class PunchEligibility:
    is_authorized_location: bool
    is_within_fence: bool

    @property
    def is_valid_punch(self) -> bool:
        return self.is_authorized_location and self.is_within_fence


def check_punch_eligibility(employee, location, point, as_of=None) -> PunchEligibility:
    """供第 5 階段打卡流程使用：回傳授權與定位兩項獨立判斷結果，
    不在此處決定是否放行打卡——未授權或不在圍籬內不代表直接拒絕，
    而是打卡流程要標記異常、送主管補簽核（勞基法第 30 條備置出勤紀錄的義務）。"""
    return PunchEligibility(
        is_authorized_location=has_active_location_permission(employee, location, as_of=as_of),
        is_within_fence=is_point_within_fence(location, point),
    )
