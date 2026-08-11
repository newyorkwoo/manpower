from rest_framework import serializers

from apps.approvals.models import ApprovalStepStatus
from apps.compliance.workdays import count_working_days
from apps.leave.models import LeaveRequest, LeaveRequestStatus, LeaveType, OvertimeRequest


class LeaveTypeSerializer(serializers.ModelSerializer):
    class Meta:
        model = LeaveType
        fields = ["id", "code", "name", "is_paid", "requires_approval"]


class LeaveRequestSerializer(serializers.ModelSerializer):
    rejection_reason = serializers.SerializerMethodField()

    class Meta:
        model = LeaveRequest
        fields = [
            "id",
            "employee",
            "leave_type",
            "start_date",
            "end_date",
            "days",
            "reason",
            "status",
            "rejection_reason",
            "approval_flow",
            "created_at",
        ]
        read_only_fields = ["id", "employee", "days", "status", "approval_flow", "created_at"]

    def get_rejection_reason(self, obj):
        if obj.status != LeaveRequestStatus.REJECTED or not obj.approval_flow_id:
            return None
        step = next(
            (s for s in obj.approval_flow.steps.all() if s.status == ApprovalStepStatus.REJECTED),
            None,
        )
        return step.comment if step else None

    def validate(self, attrs):
        start = attrs.get("start_date")
        end = attrs.get("end_date")
        if start and end:
            if end < start:
                raise serializers.ValidationError({"detail": "結束日期不可早於起始日期。"})
            request = self.context.get("request")
            employee = getattr(request.user, "employee", None) if request else None
            if employee is not None and count_working_days(start, end, employee.legal_entity_id) <= 0:
                raise serializers.ValidationError({"detail": "所選期間內沒有需請假的工作日（皆為例假、休息日或國定假日）。"})
        return attrs


class OvertimeRequestSerializer(serializers.ModelSerializer):
    class Meta:
        model = OvertimeRequest
        fields = [
            "id",
            "employee",
            "date",
            "start_time",
            "end_time",
            "hours",
            "day_type",
            "pay_multiplier_breakdown",
            "total_pay_multiplier",
            "reason",
            "status",
            "approval_flow",
            "created_at",
        ]
        read_only_fields = [
            "id",
            "employee",
            "status",
            "approval_flow",
            "pay_multiplier_breakdown",
            "total_pay_multiplier",
            "created_at",
        ]
