from rest_framework import serializers

from apps.approvals.models import ApprovalStep


class ApprovalStepSerializer(serializers.ModelSerializer):
    target_type = serializers.SerializerMethodField()
    target_summary = serializers.SerializerMethodField()

    class Meta:
        model = ApprovalStep
        fields = [
            "id",
            "approval_flow",
            "step_order",
            "approver",
            "delegated_from",
            "status",
            "acted_at",
            "comment",
            "target_type",
            "target_summary",
        ]
        read_only_fields = fields

    def get_target_type(self, step):
        return step.approval_flow.content_type.model

    def get_target_summary(self, step):
        target = step.approval_flow.target
        return getattr(target, "approval_summary", str(target))


class ApprovalActionSerializer(serializers.Serializer):
    comment = serializers.CharField(required=False, allow_blank=True, default="")
