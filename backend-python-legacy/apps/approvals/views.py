from django.db.models import Q
from rest_framework import status
from rest_framework.decorators import action
from rest_framework.exceptions import ValidationError
from rest_framework.response import Response
from rest_framework.viewsets import ReadOnlyModelViewSet

from apps.approvals.models import ApprovalStep, ApprovalStepStatus
from apps.approvals.serializers import ApprovalActionSerializer, ApprovalStepSerializer
from apps.approvals.services import advance_approval_flow
from apps.common.exceptions import DomainValidationError


class ApprovalStepViewSet(ReadOnlyModelViewSet):
    serializer_class = ApprovalStepSerializer

    def get_queryset(self):
        user = self.request.user
        return ApprovalStep.objects.filter(Q(approver=user) | Q(delegated_from=user)).select_related(
            "approval_flow", "approval_flow__content_type", "approver", "delegated_from"
        )

    def _act(self, request, pk, approved):
        step = self.get_object()
        if step.approver_id != request.user.id:
            return Response({"detail": "您不是此簽核步驟的核准人。"}, status=status.HTTP_403_FORBIDDEN)
        if step.status != ApprovalStepStatus.PENDING:
            return Response({"detail": "此步驟已處理過，無法重複操作。"}, status=status.HTTP_400_BAD_REQUEST)

        action_serializer = ApprovalActionSerializer(data=request.data)
        action_serializer.is_valid(raise_exception=True)

        try:
            step = advance_approval_flow(
                step=step, approved=approved, actor=request.user, comment=action_serializer.validated_data["comment"]
            )
        except DomainValidationError as exc:
            # target.on_approved()（例如 LeaveRequest 的餘額充足性檢查）拋出的業務
            # 規則錯誤，approvals app 不需要認識是哪個具體類型丟出來的，統一轉換。
            raise ValidationError(exc.detail) from exc

        return Response(ApprovalStepSerializer(step).data)

    @action(detail=True, methods=["post"])
    def approve(self, request, pk=None):
        return self._act(request, pk, True)

    @action(detail=True, methods=["post"])
    def reject(self, request, pk=None):
        return self._act(request, pk, False)
