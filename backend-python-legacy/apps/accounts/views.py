from django.contrib.contenttypes.models import ContentType
from django.utils import timezone
from rest_framework.decorators import api_view
from rest_framework.exceptions import PermissionDenied, ValidationError
from rest_framework.response import Response
from rest_framework_simplejwt.views import TokenObtainPairView

from apps.accounts.mfa import generate_secret, provisioning_uri, qr_code_data_uri, verify_totp
from apps.accounts.models import PRIVACY_NOTICE_VERSION
from apps.accounts.serializers import MfaRequiredError, MfaTokenObtainPairSerializer, UserMeSerializer
from apps.attendance.models import PunchCorrectionRequest, PunchRecord
from apps.attendance.serializers import PunchCorrectionRequestSerializer, PunchRecordSerializer
from apps.audit.models import ActionType, AuditLog
from apps.employees.serializers import EmployeeSerializer
from apps.leave.models import LeaveRequest, OvertimeRequest
from apps.leave.serializers import LeaveRequestSerializer, OvertimeRequestSerializer


class MfaTokenObtainPairView(TokenObtainPairView):
    serializer_class = MfaTokenObtainPairSerializer

    def post(self, request, *args, **kwargs):
        serializer = self.get_serializer(data=request.data)
        try:
            serializer.is_valid(raise_exception=True)
        except MfaRequiredError as exc:
            return Response({"detail": str(exc), "mfa_required": True}, status=exc.status_code)
        return Response(serializer.validated_data, status=200)


@api_view(["GET"])
def me(request):
    return Response(UserMeSerializer(request.user).data)


@api_view(["POST"])
def mfa_setup(request):
    """產生新的 TOTP 密鑰並回傳供驗證器 App 掃描的 QR Code；此時尚未生效，
    需再呼叫 mfa_confirm 並附上一次正確驗證碼才會真正啟用（見落差分析 F-2）。"""
    secret = generate_secret()
    request.user.mfa_secret = secret
    request.user.mfa_enabled = False
    request.user.save(update_fields=["mfa_secret", "mfa_enabled"])
    uri = provisioning_uri(request.user, secret)
    return Response({"secret": secret, "provisioning_uri": uri, "qr_code": qr_code_data_uri(uri)})


@api_view(["POST"])
def mfa_confirm(request):
    code = request.data.get("code", "")
    if not verify_totp(request.user, code):
        raise ValidationError({"detail": "驗證碼錯誤，請確認驗證器 App 內的裝置時間正確後再試一次。"})
    request.user.mfa_enabled = True
    request.user.save(update_fields=["mfa_enabled"])
    return Response(UserMeSerializer(request.user).data)


@api_view(["POST"])
def mfa_disable(request):
    if not request.user.check_password(request.data.get("password", "")):
        raise ValidationError({"detail": "密碼不正確。"})
    request.user.mfa_enabled = False
    request.user.mfa_secret = ""
    request.user.save(update_fields=["mfa_enabled", "mfa_secret"])
    return Response(UserMeSerializer(request.user).data)


@api_view(["POST"])
def privacy_notice_ack(request):
    """個資蒐集告知事項的同意紀錄（個資法 §8、§9）。"""
    request.user.privacy_notice_ack_version = PRIVACY_NOTICE_VERSION
    request.user.privacy_notice_ack_at = timezone.now()
    request.user.save(update_fields=["privacy_notice_ack_version", "privacy_notice_ack_at"])
    return Response(UserMeSerializer(request.user).data)


@api_view(["GET"])
def my_data_export(request):
    """當事人自助查詢／複製自己的個資（個資法 §3、§11）。彙整本人在系統中的
    主要個資：員工基本資料、打卡紀錄、補打卡申請、請假／加班申請。"""
    employee = getattr(request.user, "employee", None)
    if employee is None:
        raise PermissionDenied("此帳號未關聯員工主檔，無法匯出資料。")

    punch_records = PunchRecordSerializer(PunchRecord.objects.filter(employee=employee), many=True).data
    punch_correction_requests = PunchCorrectionRequestSerializer(
        PunchCorrectionRequest.objects.filter(employee=employee), many=True
    ).data
    leave_requests = LeaveRequestSerializer(LeaveRequest.objects.filter(employee=employee), many=True).data
    overtime_requests = OvertimeRequestSerializer(
        OvertimeRequest.objects.filter(employee=employee), many=True
    ).data

    # 個資匯出留痕（見落差分析 F-1）：本人自助匯出風險較低，但仍留下軌跡供事後追查是否異常。
    AuditLog.objects.create(
        actor=request.user,
        action_type=ActionType.DATA_EXPORT,
        content_type=ContentType.objects.get_for_model(employee),
        object_id=employee.pk,
        reason="當事人自助匯出個人資料",
        new_value={
            "punch_records": len(punch_records),
            "punch_correction_requests": len(punch_correction_requests),
            "leave_requests": len(leave_requests),
            "overtime_requests": len(overtime_requests),
        },
        ip_address=request.META.get("REMOTE_ADDR"),
        user_agent=request.META.get("HTTP_USER_AGENT", ""),
    )

    return Response(
        {
            "exported_at": timezone.now().isoformat(),
            "employee": EmployeeSerializer(employee).data,
            "punch_records": punch_records,
            "punch_correction_requests": punch_correction_requests,
            "leave_requests": leave_requests,
            "overtime_requests": overtime_requests,
        }
    )
