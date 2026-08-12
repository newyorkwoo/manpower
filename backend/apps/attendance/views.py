from rest_framework.decorators import action
from rest_framework.exceptions import ValidationError
from rest_framework.permissions import IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView
from rest_framework.viewsets import ModelViewSet, ReadOnlyModelViewSet

from apps.accounts.permissions import IsManagerRole
from apps.accounts.selectors import visible_employees_queryset
from apps.approvals.mixins import SelfServiceRequestMixin
from apps.attendance.models import PunchCorrectionRequest, PunchRecord
from apps.attendance.serializers import (
    PunchCorrectionRequestSerializer,
    PunchRecordReviewSerializer,
    PunchRecordSerializer,
    PunchRequestSerializer,
)
from apps.attendance.services import MockLocationDetected, review_punch_anomaly, submit_punch


class PunchView(APIView):
    def post(self, request):
        employee = getattr(request.user, "employee", None)
        if employee is None:
            return Response({"detail": "此帳號未關聯員工主檔，無法打卡。"}, status=403)

        request_serializer = PunchRequestSerializer(data=request.data)
        request_serializer.is_valid(raise_exception=True)
        data = request_serializer.validated_data

        try:
            punch = submit_punch(employee=employee, actor=request.user, data=data, request=request)
        except MockLocationDetected:
            return Response({"detail": "偵測到模擬定位，打卡已被拒絕並記錄。"}, status=400)

        return Response(PunchRecordSerializer(punch).data, status=201)


def _parse_bool_param(value):
    if value is None:
        return None
    return value.lower() in ("1", "true", "yes")


class PunchRecordViewSet(ReadOnlyModelViewSet):
    serializer_class = PunchRecordSerializer

    def get_queryset(self):
        queryset = PunchRecord.objects.filter(
            employee__in=visible_employees_queryset(self.request.user)
        ).select_related("employee", "location", "reviewed_by", "reviewed_by__employee")

        is_anomaly = _parse_bool_param(self.request.query_params.get("is_anomaly"))
        if is_anomaly is not None:
            queryset = queryset.filter(is_anomaly=is_anomaly)

        is_reviewed = _parse_bool_param(self.request.query_params.get("is_reviewed"))
        if is_reviewed is not None:
            queryset = queryset.filter(is_reviewed=is_reviewed)

        return queryset

    @action(detail=True, methods=["post"], permission_classes=[IsAuthenticated, IsManagerRole])
    def review(self, request, pk=None):
        record = self.get_object()
        if not record.is_anomaly:
            raise ValidationError({"detail": "此打卡紀錄沒有異常標記，無需審閱。"})
        if record.is_reviewed:
            raise ValidationError({"detail": "此打卡紀錄已審閱過。"})

        serializer = PunchRecordReviewSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)
        note = serializer.validated_data["note"]

        record = review_punch_anomaly(record=record, actor=request.user, note=note, request=request)

        return Response(PunchRecordSerializer(record).data)


class PunchCorrectionRequestViewSet(SelfServiceRequestMixin, ModelViewSet):
    serializer_class = PunchCorrectionRequestSerializer

    def queryset_for_scope(self):
        return PunchCorrectionRequest.objects.filter(
            employee__in=visible_employees_queryset(self.request.user)
        ).select_related("target_punch_record", "location")
