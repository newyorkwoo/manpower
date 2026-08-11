from dataclasses import dataclass

from django.contrib.gis.measure import D

from apps.locations.models import EmployeeLocationPermission, FenceType, GrantType, Location, PermissionSource


def is_point_within_fence(location: Location, point) -> bool:
    if location.fence_type == FenceType.CIRCLE:
        return Location.objects.filter(
            pk=location.pk, point__dwithin=(point, D(m=location.fence_radius_meters))
        ).exists()
    return Location.objects.filter(pk=location.pk, fence_polygon__covers=point).exists()


def has_active_location_permission(employee, location, as_of=None) -> bool:
    """群組授權為底、個人授權可加可減：
    - 有作用中的個人（INDIVIDUAL）紀錄時，以該紀錄的 grant_type 為準
      （REVOKE 覆蓋群組授權；GRANT 即使沒有群組授權也放行）
    - 沒有個人紀錄時，退回群組授權（DEPARTMENT/JOB_GROUP 來源、grant_type=GRANT）判斷
    """
    permissions = EmployeeLocationPermission.objects.active(as_of=as_of).filter(employee=employee, location=location)

    individual = permissions.filter(permission_source=PermissionSource.INDIVIDUAL).order_by("-granted_at").first()
    if individual is not None:
        return individual.grant_type == GrantType.GRANT

    return permissions.filter(
        permission_source__in=[PermissionSource.DEPARTMENT, PermissionSource.JOB_GROUP],
        grant_type=GrantType.GRANT,
    ).exists()


def authorized_locations_queryset(employee, as_of=None):
    """回傳員工目前有效打卡權限的地點清單（套用與 has_active_location_permission 相同的
    群組為底、個人可加可減規則），供員工打卡畫面選擇地點使用。"""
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
