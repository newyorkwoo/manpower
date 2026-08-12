from rest_framework.exceptions import PermissionDenied
from rest_framework.generics import ListAPIView
from rest_framework.viewsets import ModelViewSet

from apps.accounts.permissions import IsAdminRole
from apps.accounts.selectors import visible_employees_queryset, visible_locations_queryset
from apps.locations.geofencing import authorized_locations_queryset
from apps.locations.models import EmployeeLocationPermission
from apps.locations.serializers import EmployeeLocationPermissionSerializer, LocationSerializer
from apps.locations.services import record_location_permission_change


class LocationViewSet(ModelViewSet):
    serializer_class = LocationSerializer
    permission_classes = [IsAdminRole]

    def get_queryset(self):
        return visible_locations_queryset(self.request.user).select_related("legal_entity")


class EmployeeLocationPermissionViewSet(ModelViewSet):
    serializer_class = EmployeeLocationPermissionSerializer
    permission_classes = [IsAdminRole]

    def get_queryset(self):
        return (
            EmployeeLocationPermission.objects.filter(employee__in=visible_employees_queryset(self.request.user))
            .filter(location__in=visible_locations_queryset(self.request.user))
            .select_related("employee", "location")
        )

    def perform_create(self, serializer):
        permission = serializer.save(granted_by=self.request.user)
        record_location_permission_change(
            actor=self.request.user, permission=permission, reason="透過 API 建立打卡地點授權", request=self.request
        )

    def perform_update(self, serializer):
        permission = serializer.save()
        record_location_permission_change(
            actor=self.request.user, permission=permission, reason="透過 API 修改打卡地點授權", request=self.request
        )

    def perform_destroy(self, instance):
        record_location_permission_change(
            actor=self.request.user, permission=instance, reason="透過 API 刪除打卡地點授權", request=self.request
        )
        instance.delete()


class MyLocationsView(ListAPIView):
    """員工本人目前有效打卡權限的地點清單，供打卡畫面選擇地點使用（非管理用途，不受 IsAdminRole 限制）。"""

    serializer_class = LocationSerializer

    def get_queryset(self):
        employee = getattr(self.request.user, "employee", None)
        if employee is None:
            raise PermissionDenied("此帳號未關聯員工主檔。")
        return authorized_locations_queryset(employee).select_related("legal_entity")
