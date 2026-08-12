from rest_framework import serializers
from rest_framework_gis.fields import GeometryField

from apps.attendance.models import CorrectionAction, PunchCorrectionRequest, PunchRecord, PunchType
from apps.locations.models import Location


class PunchRequestSerializer(serializers.Serializer):
    location = serializers.PrimaryKeyRelatedField(queryset=Location.objects.filter(is_active=True))
    punch_type = serializers.ChoiceField(choices=PunchType.choices)
    point = GeometryField()
    accuracy_meters = serializers.FloatField(required=False, allow_null=True, min_value=0)
    device_id = serializers.CharField(max_length=255)
    device_timestamp = serializers.DateTimeField(required=False, allow_null=True)
    is_mock_location = serializers.BooleanField(required=False, default=False)


class PunchRecordSerializer(serializers.ModelSerializer):
    point = GeometryField()
    employee_display = serializers.SerializerMethodField()
    location_display = serializers.SerializerMethodField()
    reviewed_by_display = serializers.SerializerMethodField()

    class Meta:
        model = PunchRecord
        fields = [
            "id",
            "employee",
            "employee_display",
            "location",
            "location_display",
            "punch_type",
            "timestamp",
            "point",
            "gps_accuracy_meters",
            "device_id",
            "device_timestamp",
            "is_within_fence",
            "is_authorized_location",
            "anomaly_reasons",
            "is_anomaly",
            "is_reviewed",
            "reviewed_by",
            "reviewed_by_display",
            "reviewed_at",
            "review_note",
        ]
        read_only_fields = fields

    def get_employee_display(self, record):
        return f"{record.employee.employee_no} {record.employee.name}"

    def get_location_display(self, record):
        return f"{record.location.name}（{record.location.code}）"

    def get_reviewed_by_display(self, record):
        if record.reviewed_by is None:
            return None
        reviewer_employee = getattr(record.reviewed_by, "employee", None)
        if reviewer_employee is not None:
            return f"{reviewer_employee.employee_no} {reviewer_employee.name}"
        return record.reviewed_by.employee_no


class PunchRecordReviewSerializer(serializers.Serializer):
    note = serializers.CharField(required=False, allow_blank=True, default="")


class PunchCorrectionRequestSerializer(serializers.ModelSerializer):
    class Meta:
        model = PunchCorrectionRequest
        fields = [
            "id",
            "employee",
            "action",
            "target_punch_record",
            "location",
            "punch_type",
            "corrected_timestamp",
            "reason",
            "status",
            "approval_flow",
            "created_at",
        ]
        read_only_fields = ["id", "employee", "status", "approval_flow", "created_at"]

    def validate(self, attrs):
        action = attrs.get("action")
        target = attrs.get("target_punch_record")

        if action == CorrectionAction.MODIFY and target is None:
            raise serializers.ValidationError({"target_punch_record": "修正既有打卡時間需指定目標打卡紀錄。"})
        if action == CorrectionAction.ADD and target is not None:
            raise serializers.ValidationError({"target_punch_record": "新增缺漏打卡不可指定目標打卡紀錄。"})

        request = self.context.get("request")
        if target is not None and request is not None:
            employee = getattr(request.user, "employee", None)
            if employee is not None and target.employee_id != employee.id:
                raise serializers.ValidationError({"target_punch_record": "只能修正本人的打卡紀錄。"})

        return attrs
