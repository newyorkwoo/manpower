from rest_framework.exceptions import PermissionDenied
from rest_framework.viewsets import ModelViewSet

from apps.accounts.permissions import IsAdminRole
from apps.accounts.selectors import admin_legal_entity_scope, visible_employees_queryset
from apps.compliance.models import DataSubjectRequest, Holiday
from apps.compliance.serializers import DataSubjectRequestSerializer, HolidaySerializer


class HolidayViewSet(ModelViewSet):
    serializer_class = HolidaySerializer
    permission_classes = [IsAdminRole]

    def get_queryset(self):
        unrestricted, legal_entity_ids = admin_legal_entity_scope(self.request.user)
        queryset = Holiday.objects.select_related("legal_entity")
        if unrestricted:
            return queryset
        return queryset.filter(legal_entity_id__in=legal_entity_ids)


class DataSubjectRequestViewSet(ModelViewSet):
    """個資法 §3、§11 當事人權利自助申請入口：本人可提出並查看自己的請求，
    受理／處理（含是否可執行刪除等法定判斷）目前於 Django Admin 進行——
    本 API 只負責「進得來、看得到自己的狀態」，不做自動核准/執行。"""

    serializer_class = DataSubjectRequestSerializer
    http_method_names = ["get", "post", "head", "options"]

    def get_queryset(self):
        base = DataSubjectRequest.objects.select_related("employee")
        return base.filter(employee__in=visible_employees_queryset(self.request.user))

    def perform_create(self, serializer):
        employee = getattr(self.request.user, "employee", None)
        if employee is None:
            raise PermissionDenied("此帳號未關聯員工主檔，無法提出請求。")
        serializer.save(employee=employee)
