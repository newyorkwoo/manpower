from rest_framework import serializers
from rest_framework_gis.fields import GeometryField

from apps.locations.models import EmployeeLocationPermission, Location
from apps.locations.services import (
    LocationScopeError,
    validate_employee_location_permission_scope,
    validate_location_legal_entity_scope,
)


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
        try:
            validate_location_legal_entity_scope(request.user, legal_entity)
        except LocationScopeError as exc:
            raise serializers.ValidationError(exc.detail) from exc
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

        try:
            validate_employee_location_permission_scope(request.user, employee=employee, location=location)
        except LocationScopeError as exc:
            raise serializers.ValidationError(exc.detail) from exc
        return attrs
