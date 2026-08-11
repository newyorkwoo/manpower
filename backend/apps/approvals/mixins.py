from django.db import transaction
from rest_framework.exceptions import PermissionDenied, ValidationError

from apps.approvals.resolvers import ApprovalResolutionError
from apps.approvals.services import start_approval_flow


class SelfServiceRequestMixin:
    """自助送出的簽核類申請（請假、加班、補打卡等）共用：本人送出後自動啟動簽核流程。
    不開放 PUT/PATCH/DELETE：送出後的異動走簽核（核准/駁回），非直接編輯的範疇。"""

    http_method_names = ["get", "post", "head", "options"]

    def get_queryset(self):
        return self.queryset_for_scope().select_related("employee")

    def perform_create(self, serializer):
        employee = getattr(self.request.user, "employee", None)
        if employee is None:
            raise PermissionDenied("此帳號未關聯員工主檔，無法提出申請。")

        with transaction.atomic():
            instance = serializer.save(employee=employee)
            try:
                flow = start_approval_flow(self.request.user, instance)
            except ApprovalResolutionError as exc:
                raise ValidationError({"detail": str(exc)})
            instance.approval_flow = flow
            instance.save(update_fields=["approval_flow"])
