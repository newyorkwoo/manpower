from rest_framework import serializers

from apps.accounts.selectors import admin_legal_entity_scope
from apps.compliance.models import DataSubjectRequest, Holiday


class HolidaySerializer(serializers.ModelSerializer):
    class Meta:
        model = Holiday
        fields = ["id", "legal_entity", "date", "name", "is_active"]

    def validate_legal_entity(self, legal_entity):
        request = self.context["request"]
        unrestricted, legal_entity_ids = admin_legal_entity_scope(request.user)
        if not unrestricted and legal_entity.id not in legal_entity_ids:
            raise serializers.ValidationError("您沒有權限在此法人底下建立/修改假日。")
        return legal_entity


class DataSubjectRequestSerializer(serializers.ModelSerializer):
    class Meta:
        model = DataSubjectRequest
        fields = [
            "id",
            "employee",
            "request_type",
            "detail",
            "status",
            "resolved_by",
            "resolved_at",
            "resolution_note",
            "created_at",
        ]
        read_only_fields = [
            "id",
            "employee",
            "status",
            "resolved_by",
            "resolved_at",
            "resolution_note",
            "created_at",
        ]
