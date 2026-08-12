from rest_framework import serializers
from rest_framework_gis.fields import GeometryField

from apps.accounts.selectors import admin_legal_entity_scope, visible_employees_queryset, visible_locations_queryset
from apps.locations.models import EmployeeLocationPermission, Location


class LocationSerializer(serializers.ModelSerializer):
    point = GeometryField()
    fence_polygon = GeometryField(required=False, allow_null=True)

    class Meta:
        model = Location
        fields = [
            "id",
            "code",
            "name",
            "legal_entity",
            "address",
            "point",
            "fence_type",
            "fence_radius_meters",
            "fence_polygon",
            "aux_verification_required",
            "aux_logic",
            "wifi_bssid_whitelist",
            "ip_whitelist",
            "nfc_tag_id",
            "qr_code_enabled",
            "is_active",
            "effective_from",
            "effective_to",
        ]

    def validate_legal_entity(self, legal_entity):
        request = self.context["request"]
        unrestricted, legal_entity_ids = admin_legal_entity_scope(request.user)
        if not unrestricted and legal_entity.id not in legal_entity_ids:
            raise serializers.ValidationError("您沒有權限在此法人底下建立/修改打卡地點。")
        return legal_entity


class EmployeeLocationPermissionSerializer(serializers.ModelSerializer):
    class Meta:
        model = EmployeeLocationPermission
        fields = [
            "id",
            "employee",
            "location",
            "is_primary",
            "permission_source",
            "grant_type",
            "source_group_permission",
            "effective_from",
            "effective_to",
            "granted_by",
            "granted_at",
        ]
        read_only_fields = ["granted_by", "granted_at"]

    def validate(self, attrs):
        request = self.context["request"]
        employee = attrs.get("employee") or getattr(self.instance, "employee", None)
        location = attrs.get("location") or getattr(self.instance, "location", None)

        if employee and not visible_employees_queryset(request.user).filter(pk=employee.pk).exists():
            raise serializers.ValidationError({"employee": "您沒有權限管理此員工的打卡地點授權。"})
        if location and not visible_locations_queryset(request.user).filter(pk=location.pk).exists():
            raise serializers.ValidationError({"location": "您沒有權限管理此打卡地點的授權。"})
        return attrs
