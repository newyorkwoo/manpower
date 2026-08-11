from django.db.models import Q
from django.utils import timezone
from rest_framework import status
from rest_framework.decorators import action
from rest_framework.response import Response
from rest_framework.viewsets import ReadOnlyModelViewSet

from apps.approvals.models import ApprovalStatus, ApprovalStepStatus, ApprovalStep
from apps.approvals.serializers import ApprovalActionSerializer, ApprovalStepSerializer


class ApprovalStepViewSet(ReadOnlyModelViewSet):
    serializer_class = ApprovalStepSerializer

    def get_queryset(self):
        user = self.request.user
        return ApprovalStep.objects.filter(Q(approver=user) | Q(delegated_from=user)).select_related(
            "approval_flow", "approval_flow__content_type", "approver", "delegated_from"
        )

    def _act(self, request, pk, new_status):
        step = self.get_object()
        if step.approver_id != request.user.id:
            return Response({"detail": "您不是此簽核步驟的核准人。"}, status=status.HTTP_403_FORBIDDEN)
        if step.status != ApprovalStepStatus.PENDING:
            return Response({"detail": "此步驟已處理過，無法重複操作。"}, status=status.HTTP_400_BAD_REQUEST)

        action_serializer = ApprovalActionSerializer(data=request.data)
        action_serializer.is_valid(raise_exception=True)

        step.status = new_status
        step.acted_at = timezone.now()
        step.comment = action_serializer.validated_data["comment"]
        step.save(update_fields=["status", "acted_at", "comment"])

        flow = step.approval_flow
        # 目前僅支援單步簽核，此步驟結束即整個流程結束
        flow.status = ApprovalStatus.APPROVED if new_status == ApprovalStepStatus.APPROVED else ApprovalStatus.REJECTED
        flow.save(update_fields=["status"])

        target = flow.target
        if new_status == ApprovalStepStatus.APPROVED:
            target.on_approved(actor=request.user)
        else:
            target.on_rejected(actor=request.user)

        return Response(ApprovalStepSerializer(step).data)

    @action(detail=True, methods=["post"])
    def approve(self, request, pk=None):
        return self._act(request, pk, ApprovalStepStatus.APPROVED)

    @action(detail=True, methods=["post"])
    def reject(self, request, pk=None):
        return self._act(request, pk, ApprovalStepStatus.REJECTED)
