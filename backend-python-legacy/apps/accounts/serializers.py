from rest_framework import exceptions, serializers
from rest_framework_simplejwt.serializers import TokenObtainPairSerializer

from apps.accounts.mfa import verify_totp
from apps.accounts.models import PRIVACY_NOTICE_VERSION, RoleAssignment, User


class MfaRequiredError(exceptions.APIException):
    """跟一般驗證失敗（401）分開：這是「帳密正確，但還缺 TOTP 驗證碼」，
    讓前端可以據此判斷要跳出輸入驗證碼的畫面，而不是當成帳密錯誤處理。"""

    status_code = 400
    default_detail = "此帳號已啟用多因子驗證，請提供驗證碼。"
    default_code = "mfa_required"


class RoleAssignmentSerializer(serializers.ModelSerializer):
    legal_entity = serializers.CharField(source="legal_entity.code", default=None)
    department = serializers.CharField(source="department.code", default=None)

    class Meta:
        model = RoleAssignment
        fields = ["role", "scope_type", "legal_entity", "department", "effective_from", "effective_to"]


class UserMeSerializer(serializers.ModelSerializer):
    active_roles = serializers.SerializerMethodField()
    employee = serializers.SerializerMethodField()
    privacy_notice_current_version = serializers.SerializerMethodField()

    class Meta:
        model = User
        fields = [
            "employee_no",
            "is_staff",
            "is_superuser",
            "active_roles",
            "employee",
            "privacy_notice_ack_version",
            "privacy_notice_ack_at",
            "privacy_notice_current_version",
            "mfa_enabled",
        ]

    def get_privacy_notice_current_version(self, user):
        return PRIVACY_NOTICE_VERSION

    def get_active_roles(self, user):
        return RoleAssignmentSerializer(RoleAssignment.objects.active().filter(user=user), many=True).data

    def get_employee(self, user):
        employee = getattr(user, "employee", None)
        if employee is None:
            return None
        return {
            "id": str(employee.id),
            "name": employee.name,
            "department": employee.department.name,
        }


class MfaTokenObtainPairSerializer(TokenObtainPairSerializer):
    """帳號已啟用 MFA 時，帳密正確仍不足以換到 token，須於同一請求一併附上
    當下的 TOTP 驗證碼（見落差分析 F-2）。不使用獨立的「挑戰 token」機制，
    刻意讓帳密在第二次請求時一併重送——複雜度換來的唯一好處是少一個新的狀態物件，
    安全性不受影響，因為登入端點本來就已經有 axes 節流保護（見 D-3）。"""

    mfa_code = serializers.CharField(required=False, allow_blank=True, write_only=True)

    def validate(self, attrs):
        mfa_code = attrs.pop("mfa_code", "")
        data = super().validate(attrs)

        if self.user.mfa_enabled:
            if not mfa_code:
                raise MfaRequiredError("此帳號已啟用多因子驗證，請提供驗證碼。")
            if not verify_totp(self.user, mfa_code):
                raise MfaRequiredError("驗證碼錯誤或已過期。")

        return data
