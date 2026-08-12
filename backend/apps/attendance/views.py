from django.contrib.contenttypes.models import ContentType
from django.utils import timezone
from rest_framework.decorators import action
from rest_framework.exceptions import ValidationError
from rest_framework.permissions import IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView
from rest_framework.viewsets import ModelViewSet, ReadOnlyModelViewSet

from apps.accounts.permissions import IsManagerRole
from apps.accounts.selectors import visible_employees_queryset
from apps.approvals.mixins import SelfServiceRequestMixin
from apps.attendance.anomalies import has_clock_drift, has_cross_location_punch_today
from apps.attendance.devices import resolve_device_binding
from apps.attendance.models import AnomalyReason, PunchCorrectionRequest, PunchRecord
from apps.attendance.serializers import (
    PunchCorrectionRequestSerializer,
    PunchRecordReviewSerializer,
    PunchRecordSerializer,
    PunchRequestSerializer,
)
from apps.audit.models import ActionType, AuditLog
from apps.locations.geofencing import check_punch_eligibility

LOW_GPS_ACCURACY_THRESHOLD_METERS = 100


class PunchView(APIView):
    def post(self, request):
        employee = getattr(request.user, "employee", None)
        if employee is None:
            return Response({"detail": "此帳號未關聯員工主檔，無法打卡。"}, status=403)

        request_serializer = PunchRequestSerializer(data=request.data)
        request_serializer.is_valid(raise_exception=True)
        data = request_serializer.validated_data

        if data.get("is_mock_location"):
            AuditLog.objects.create(
                actor=request.user,
                action_type=ActionType.MOCK_LOCATION_DETECTED,
                content_type=ContentType.objects.get_for_model(employee.__class__),
                object_id=employee.pk,
                reason="偵測到模擬定位，打卡請求已拒絕。",
                new_value={
                    "device_id": data["device_id"],
                    "location_id": str(data["location"].id),
                },
                ip_address=request.META.get("REMOTE_ADDR"),
                user_agent=request.META.get("HTTP_USER_AGENT", ""),
            )
            return Response({"detail": "偵測到模擬定位，打卡已被拒絕並記錄。"}, status=400)

        location = data["location"]
        point = data["point"]
        now = timezone.now()

        eligibility = check_punch_eligibility(employee, location, point)
        is_recognized_device, _ = resolve_device_binding(employee, data["device_id"])
        accuracy = data.get("accuracy_meters")
        device_timestamp = data.get("device_timestamp")

        anomaly_reasons = []
        if not eligibility.is_authorized_location:
            anomaly_reasons.append(AnomalyReason.UNAUTHORIZED_LOCATION)
        if not eligibility.is_within_fence:
            anomaly_reasons.append(AnomalyReason.OUT_OF_FENCE)
        if accuracy is not None and accuracy > LOW_GPS_ACCURACY_THRESHOLD_METERS:
            anomaly_reasons.append(AnomalyReason.LOW_GPS_ACCURACY)
        if not is_recognized_device:
            anomaly_reasons.append(AnomalyReason.UNRECOGNIZED_DEVICE)
        if has_clock_drift(device_timestamp, as_of=now):
            anomaly_reasons.append(AnomalyReason.CLOCK_DRIFT)
        if has_cross_location_punch_today(employee, location, as_of=now):
            anomaly_reasons.append(AnomalyReason.CROSS_LOCATION)

        punch = PunchRecord.objects.create(
            employee=employee,
            location=location,
            punch_type=data["punch_type"],
            point=point,
            gps_accuracy_meters=accuracy,
            device_id=data["device_id"],
            device_timestamp=device_timestamp,
            is_within_fence=eligibility.is_within_fence,
            is_authorized_location=eligibility.is_authorized_location,
            anomaly_reasons=anomaly_reasons,
            is_anomaly=bool(anomaly_reasons),
        )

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

        record.is_reviewed = True
        record.reviewed_by = request.user
        record.reviewed_at = timezone.now()
        record.review_note = note
        record.save(update_fields=["is_reviewed", "reviewed_by", "reviewed_at", "review_note"])

        AuditLog.objects.create(
            actor=request.user,
            action_type=ActionType.ANOMALY_REVIEWED,
            content_type=ContentType.objects.get_for_model(PunchRecord),
            object_id=record.id,
            new_value={"anomaly_reasons": record.anomaly_reasons, "note": note},
            reason=note,
        )

        return Response(PunchRecordSerializer(record).data)


class PunchCorrectionRequestViewSet(SelfServiceRequestMixin, ModelViewSet):
    serializer_class = PunchCorrectionRequestSerializer

    def queryset_for_scope(self):
        return PunchCorrectionRequest.objects.filter(
            employee__in=visible_employees_queryset(self.request.user)
        ).select_related("target_punch_record", "location")
