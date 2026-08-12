from django.utils.dateparse import parse_date
from rest_framework.decorators import action
from rest_framework.exceptions import ValidationError
from rest_framework.response import Response
from rest_framework.viewsets import ModelViewSet, ReadOnlyModelViewSet

from apps.accounts.selectors import visible_employees_queryset
from apps.approvals.mixins import SelfServiceRequestMixin
from apps.compliance.workdays import count_working_days
from apps.leave.models import LeaveRequest, LeaveType, OvertimeRequest
from apps.leave.serializers import LeaveRequestSerializer, LeaveTypeSerializer, OvertimeRequestSerializer


class LeaveTypeViewSet(ReadOnlyModelViewSet):
    """假別主檔為系統共用參照資料（非個人資料），開放所有已登入使用者查詢供申請表單選用。"""

    serializer_class = LeaveTypeSerializer
    queryset = LeaveType.objects.filter(is_active=True)


class LeaveRequestViewSet(SelfServiceRequestMixin, ModelViewSet):
    serializer_class = LeaveRequestSerializer

    def queryset_for_scope(self):
        return LeaveRequest.objects.filter(
            employee__in=visible_employees_queryset(self.request.user)
        ).select_related("approval_flow").prefetch_related("approval_flow__steps")

    @action(detail=False, methods=["get"], url_path="calculate-days")
    def calculate_days(self, request):
        """供申請表單即時試算天數（扣除例假、休息日、國定假日），送出時仍以伺服器端計算結果為準。"""
        start = parse_date(request.query_params.get("start_date") or "")
        end = parse_date(request.query_params.get("end_date") or "")
        if not start or not end:
            raise ValidationError({"detail": "請提供正確的 start_date 與 end_date。"})
        if end < start:
            raise ValidationError({"detail": "結束日期不可早於起始日期。"})
        employee = getattr(request.user, "employee", None)
        if employee is None:
            raise ValidationError({"detail": "此帳號未關聯員工主檔。"})
        return Response({"days": count_working_days(start, end, employee.legal_entity_id)})


class OvertimeRequestViewSet(SelfServiceRequestMixin, ModelViewSet):
    serializer_class = OvertimeRequestSerializer

    def queryset_for_scope(self):
        return OvertimeRequest.objects.filter(employee__in=visible_employees_queryset(self.request.user))
